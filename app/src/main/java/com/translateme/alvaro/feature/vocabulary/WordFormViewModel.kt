package com.translateme.alvaro.feature.vocabulary

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.SavedStateHandleSaveableApi
import androidx.lifecycle.viewmodel.compose.saveable
import com.translateme.alvaro.domain.common.WriteResult
import com.translateme.alvaro.domain.translation.FailureReason
import com.translateme.alvaro.domain.translation.TranslateWord
import com.translateme.alvaro.domain.translation.TranslationCandidate
import com.translateme.alvaro.domain.translation.TranslationResult
import com.translateme.alvaro.domain.translation.TranslationSource
import com.translateme.alvaro.domain.vocabulary.AddWord
import com.translateme.alvaro.domain.vocabulary.AddWordResult
import com.translateme.alvaro.domain.vocabulary.DeleteWord
import com.translateme.alvaro.domain.vocabulary.FieldProblem
import com.translateme.alvaro.domain.vocabulary.GetWord
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import com.translateme.alvaro.domain.vocabulary.UpdateWord
import com.translateme.alvaro.domain.vocabulary.UpdateWordResult
import com.translateme.alvaro.domain.vocabulary.Word
import com.translateme.alvaro.domain.vocabulary.WordRules
import com.translateme.alvaro.ui.navigation.TopLevelKey
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val STOP_TIMEOUT_MILLIS = 5_000L

/** Sin escribir en el término, lo que se espera antes de traducir. */
private const val TRANSLATION_DELAY_MILLIS = 800L

data class WordFormUiState(
    val isEditing: Boolean = false,
    val partOfSpeech: PartOfSpeech? = null,
    val suggestions: SuggestionsUi = SuggestionsUi.Idle,
    val termError: FieldError? = null,
    val translationError: FieldError? = null,
    val canSave: Boolean = false,
    /** Texto de error encima de "Guardar". */
    val saveFailed: Boolean = false,
    val dialog: WordFormDialog? = null,
    /** Las veces que se ha vaciado para empezar otra palabra: el foco vuelve al término. */
    val clearedCount: Int = 0,
    /** La `Route` lo cumple y lo confirma con [WordFormEvent.ResultConsumed]. */
    val result: WordFormResult? = null,
)

/** Lo que se ve debajo de Traducción. */
sealed interface SuggestionsUi {
    /** No ocupa espacio. */
    data object Idle : SuggestionsUi

    data object Loading : SuggestionsUi

    data class Candidates(
        val items: ImmutableList<TranslationCandidate>,
        /** `null` si la traducción es manual. */
        val selectedIndex: Int?,
        /** La ha traducido el modelo descargado. */
        val isOffline: Boolean = false,
    ) : SuggestionsUi

    data object NotFound : SuggestionsUi

    /** Sin red y sin el modelo: solo queda escribirla. */
    data object ManualOnly : SuggestionsUi

    data object Error : SuggestionsUi
}

enum class FieldError { TOO_LONG }

sealed interface WordFormDialog {
    data object DiscardChanges : WordFormDialog

    /** La palabra que ya estaba, tal como se guardó. */
    data class Duplicate(
        val existingId: String,
        val term: String,
        val translation: String,
    ) : WordFormDialog
}

sealed interface WordFormResult {
    data object Close : WordFormResult

    /** Al guardar ya no estaba: se cierra y se avisa fuera, porque el sheet taparía el aviso. */
    data object WordDeleted : WordFormResult

    /** Sin [id] es una palabra nueva. */
    data class OpenWord(
        val id: String?,
    ) : WordFormResult

    data class Leave(
        val destination: TopLevelKey,
    ) : WordFormResult

    data object ChangeLanguage : WordFormResult
}

sealed interface WordFormEvent {
    /** "Hecho" en el teclado del término: traduce sin esperar. */
    data object TermImeDone : WordFormEvent

    data class CandidateSelected(
        val index: Int,
    ) : WordFormEvent

    data class PartOfSpeechToggled(
        val value: PartOfSpeech,
    ) : WordFormEvent

    data object SaveClicked : WordFormEvent

    /** Solo al editar. */
    data object DeleteClicked : WordFormEvent

    /** La X, atrás o deslizar el sheet. */
    data object CloseRequested : WordFormEvent

    /** Tocar otra palabra o "Añadir" con dos paneles. Sin [wordId] es una palabra nueva. */
    data class OpenOtherRequested(
        val wordId: String?,
    ) : WordFormEvent

    /** Tocar otro destino con dos paneles. */
    data class LeaveRequested(
        val destination: TopLevelKey,
    ) : WordFormEvent

    /** Tocar el botón de idioma con dos paneles. */
    data object ChangeLanguageRequested : WordFormEvent

    data object DiscardConfirmed : WordFormEvent

    data object OpenDuplicateClicked : WordFormEvent

    data object DialogDismissed : WordFormEvent

    data object ResultConsumed : WordFormEvent
}

@HiltViewModel(assistedFactory = WordFormViewModel.Factory::class)
@OptIn(SavedStateHandleSaveableApi::class)
class WordFormViewModel
    @AssistedInject
    constructor(
        /** Sin él es una palabra nueva. */
        @Assisted private val wordId: String?,
        private val addWord: AddWord,
        private val updateWord: UpdateWord,
        private val getWord: GetWord,
        private val deleteWord: DeleteWord,
        private val translateWord: TranslateWord,
        private val savedState: SavedStateHandle,
    ) : ViewModel() {
        val termField = savedState.saveable("term", saver = TextFieldState.Saver, init = ::TextFieldState)
        val translationField = savedState.saveable("translation", saver = TextFieldState.Saver, init = ::TextFieldState)
        private val partOfSpeech = savedState.getStateFlow<PartOfSpeech?>(PART_OF_SPEECH, null)
        private val isLoaded = savedState.getStateFlow(IS_LOADED, wordId == null)
        private val saving = MutableStateFlow(Saving())
        private val clearedCount = MutableStateFlow(0)
        private val suggestions = MutableStateFlow<SuggestionsUi>(SuggestionsUi.Idle)
        private val automaticTerm = savedState.getStateFlow<String?>(AUTOMATIC_TERM, null)
        private var translating: Job? = null

        /** El término que se está traduciendo o el de las sugerencias que se ven. */
        private var requestedTerm: String? = null

        val uiState: StateFlow<WordFormUiState> =
            snapshotFlow { texts() }
                // Con la misma traducción para otro término, los textos no cambian pero ya se puede guardar.
                .combine(automaticTerm) { texts, _ -> texts }
                .let { combine(it, partOfSpeech, isLoaded, saving, clearedCount, ::uiStateOf) }
                .combine(suggestions) { state, suggestions -> state.copy(suggestions = suggestions) }
                .stateIn(
                    viewModelScope,
                    SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    uiStateOf(texts(), partOfSpeech.value, isLoaded.value, saving.value, clearedCount.value),
                )

        init {
            // Tras la muerte del proceso ya están los campos, con lo que se hubiera cambiado.
            if (wordId != null && !isLoaded.value) load(wordId) else translateWhileTyping()
        }

        @AssistedFactory
        fun interface Factory {
            fun create(wordId: String?): WordFormViewModel
        }

        fun onEvent(event: WordFormEvent) =
            when (event) {
                WordFormEvent.TermImeDone -> {
                    translateNow()
                }

                is WordFormEvent.CandidateSelected -> {
                    selectCandidate(event.index)
                }

                is WordFormEvent.PartOfSpeechToggled -> {
                    savedState[PART_OF_SPEECH] = event.value.takeIf { it != partOfSpeech.value }
                }

                WordFormEvent.SaveClicked -> {
                    save()
                }

                WordFormEvent.DeleteClicked -> {
                    delete()
                }

                WordFormEvent.CloseRequested -> {
                    requestExit(WordFormResult.Close)
                }

                is WordFormEvent.OpenOtherRequested -> {
                    requestOther(event.wordId)
                }

                is WordFormEvent.LeaveRequested -> {
                    requestExit(WordFormResult.Leave(event.destination))
                }

                WordFormEvent.ChangeLanguageRequested -> {
                    requestExit(WordFormResult.ChangeLanguage)
                }

                WordFormEvent.DiscardConfirmed -> {
                    saving.value.afterDiscard?.let(::discard)
                }

                WordFormEvent.OpenDuplicateClicked -> {
                    // Sigue activo: mientras se abre la otra palabra, aquí no se guarda nada.
                    saving.update { current ->
                        current.duplicate?.let { Saving(isActive = true, result = WordFormResult.OpenWord(it.existingId)) } ?: current
                    }
                }

                WordFormEvent.DialogDismissed -> {
                    saving.update { it.copy(duplicate = null, afterDiscard = null) }
                }

                WordFormEvent.ResultConsumed -> {
                    saving.update { it.copy(result = null) }
                }
            }

        private fun load(id: String) {
            viewModelScope.launch {
                val word = getWord(id)
                if (word == null) {
                    saving.update { it.copy(result = WordFormResult.Close) }
                } else {
                    termField.setTextAndPlaceCursorAtEnd(word.term)
                    translationField.setTextAndPlaceCursorAtEnd(word.translation)
                    savedState[PART_OF_SPEECH] = word.partOfSpeech
                    savedState[ORIGINAL_TERM] = word.term
                    savedState[ORIGINAL_TRANSLATION] = word.translation
                    savedState[ORIGINAL_PART_OF_SPEECH] = word.partOfSpeech
                    savedState[IS_LOADED] = true
                    translateWhileTyping()
                }
            }
        }

        private fun translateWhileTyping() {
            // Al editar, la traducción guardada cuenta como manual.
            if (wordId == null && !savedState.contains(AUTOMATIC_TRANSLATION)) savedState[AUTOMATIC_TRANSLATION] = ""
            viewModelScope.launch { snapshotFlow { translationField.text.toString() }.collect { checkTranslationOrigin() } }
            // Tras la muerte del proceso, lo que se veía se pide otra vez.
            val restoredTerm = term()
            if (needsTranslation(restoredTerm) && !isTranslationManual()) {
                translate(restoredTerm, keepsChoice = restoredTerm == automaticTerm.value)
            }
            viewModelScope.launch { snapshotFlow { term() }.drop(1).collect(::onTermChanged) }
        }

        private fun onTermChanged(term: String) {
            val isLoading = suggestions.value == SuggestionsUi.Loading
            // "Hecho" ya la ha pedido.
            if (isLoading && term == requestedTerm) return
            translating?.cancel()
            // Lo que se ve sigue ahí hasta la petición siguiente: si no, la zona se cerraría y se abriría a cada pausa.
            if (isLoading) requestedTerm = null
            when {
                !needsTranslation(term) -> showSuggestions(null, SuggestionsUi.Idle)
                term != requestedTerm -> translate(term, delayMillis = TRANSLATION_DELAY_MILLIS)
            }
        }

        private fun translateNow() {
            val term = term()
            if (needsTranslation(term) && term != requestedTerm) translate(term)
        }

        /** El término guardado ya tiene su traducción, salvo que la haya sustituido la candidata de otro. */
        private fun needsTranslation(term: String): Boolean {
            if (WordRules.validate(term) != null) return false
            val texts = texts()
            return term != savedState.get<String>(ORIGINAL_TERM) || (texts.translation.isNotEmpty() && isTranslationOutdated(texts))
        }

        /** Cancela la petición anterior. Con [keepsChoice], la traducción que ya estaba se conserva si es una de las candidatas. */
        private fun translate(
            term: String,
            delayMillis: Long = 0,
            keepsChoice: Boolean = false,
        ) {
            translating?.cancel()
            translating =
                viewModelScope.launch {
                    delay(delayMillis)
                    showSuggestions(term, SuggestionsUi.Loading)
                    show(term, translateWord(term), keepsChoice)
                }
        }

        private fun show(
            term: String,
            result: TranslationResult,
            keepsChoice: Boolean,
        ) {
            checkTranslationOrigin()
            when (result) {
                is TranslationResult.Success -> {
                    showSuggestions(term, result.toCandidates())
                    if (isTranslationManual()) return
                    val current = translationField.text.toString()
                    val kept = if (keepsChoice) result.candidates.indexOfFirst { it.translation == current } else -1
                    if (kept >= 0) markSelected(kept) else selectCandidate(0)
                }

                TranslationResult.NotFound -> {
                    showSuggestions(term, SuggestionsUi.NotFound)
                    clearAutomaticTranslation()
                }

                // Sin término pedido, "Hecho" lo reintenta.
                is TranslationResult.Failure -> {
                    // La que ya se había elegido sigue valiendo: no hay nada que avisar.
                    val isKept = keepsChoice && translationField.text.isNotEmpty()
                    showSuggestions(null, if (isKept) SuggestionsUi.Idle else result.reason.toSuggestions())
                    if (!isKept) clearAutomaticTranslation()
                }
            }
        }

        private fun showSuggestions(
            term: String?,
            value: SuggestionsUi,
        ) {
            requestedTerm = term
            suggestions.value = value
        }

        private fun selectCandidate(index: Int) {
            val candidate = (suggestions.value as? SuggestionsUi.Candidates)?.items?.getOrNull(index) ?: return
            setAutomaticTranslation(candidate.translation, candidate.partOfSpeech)
            markSelected(index)
        }

        private fun markSelected(index: Int?) =
            suggestions.update { if (it is SuggestionsUi.Candidates) it.copy(selectedIndex = index) else it }

        /** La de otro término no vale para este. */
        private fun clearAutomaticTranslation() {
            if (!isTranslationManual()) setAutomaticTranslation("", null)
        }

        /** Sin [type], quita el que puso otra candidata, pero no el que se haya marcado a mano. */
        private fun setAutomaticTranslation(
            translation: String,
            type: PartOfSpeech?,
        ) {
            savedState[AUTOMATIC_TRANSLATION] = translation
            translationField.setTextAndPlaceCursorAtEnd(translation)
            if (type != null || partOfSpeech.value == savedState.get<PartOfSpeech>(AUTOMATIC_PART_OF_SPEECH)) {
                savedState[PART_OF_SPEECH] = type
            }
            savedState[AUTOMATIC_PART_OF_SPEECH] = type
            savedState[AUTOMATIC_TERM] = requestedTerm
        }

        /** La puso una candidata de otro término y las de este aún no han llegado. */
        private fun isTranslationOutdated(texts: Texts) =
            texts.translation == savedState.get<String>(AUTOMATIC_TRANSLATION) && texts.term.trim() != automaticTerm.value

        /** Si el usuario ha cambiado la traducción pasa a ser manual, salvo que la haya vaciado: ahí no hay nada que respetar. */
        private fun checkTranslationOrigin() {
            val translation = translationField.text.toString()
            if (translation == savedState.get<String>(AUTOMATIC_TRANSLATION)) return
            savedState[AUTOMATIC_TRANSLATION] = "".takeIf { translation.isEmpty() }
            markSelected(null)
        }

        private fun isTranslationManual() = savedState.get<String>(AUTOMATIC_TRANSLATION) == null

        private fun term() = termField.text.toString().trim()

        /** Con cambios, pregunta antes. Si se está guardando o borrando, ya se cerrará al terminar. */
        private fun requestExit(result: WordFormResult) {
            if (saving.value.isActive) return
            saving.update { if (hasChanges()) it.copy(afterDiscard = result) else closing(result) }
        }

        /** Tocar la que ya está abierta no la cambia, salvo "Añadir" con una nueva a medias. */
        private fun requestOther(id: String?) {
            if (id != wordId || (id == null && hasChanges())) requestExit(WordFormResult.OpenWord(id))
        }

        private fun discard(result: WordFormResult) {
            if (wordId == null && result == WordFormResult.OpenWord(null)) {
                // La clave sería la misma, así que se reutiliza este formulario.
                termField.clearText()
                translationField.clearText()
                savedState[PART_OF_SPEECH] = null
                savedState[AUTOMATIC_PART_OF_SPEECH] = null
                saving.value = Saving()
                clearedCount.update { it + 1 }
            } else {
                saving.value = closing(result)
            }
        }

        private fun save() {
            if (saving.value.isActive || isTranslationOutdated(texts())) return
            saving.value = Saving(isActive = true)
            viewModelScope.launch {
                val (term, translation) = texts()
                saving.value =
                    if (wordId == null) {
                        addWord(term, translation, partOfSpeech.value).toSaving()
                    } else {
                        updateWord(wordId, term, translation, partOfSpeech.value).toSaving()
                    }
            }
        }

        private fun delete() {
            if (wordId == null || saving.value.isActive) return
            saving.value = Saving(isActive = true)
            viewModelScope.launch {
                saving.value =
                    when (deleteWord(wordId)) {
                        WriteResult.Done -> closing(WordFormResult.Close)
                        WriteResult.Unexpected -> Saving(hasFailed = true)
                    }
            }
        }

        private fun texts() = Texts(termField.text.toString(), translationField.text.toString())

        private fun uiStateOf(
            texts: Texts,
            partOfSpeech: PartOfSpeech?,
            isLoaded: Boolean,
            saving: Saving,
            clearedCount: Int,
        ): WordFormUiState {
            val termProblem = WordRules.validate(texts.term)
            val translationProblem = WordRules.validate(texts.translation)
            val isValid = termProblem == null && translationProblem == null
            return WordFormUiState(
                isEditing = wordId != null,
                partOfSpeech = partOfSpeech,
                termError = termProblem.toFieldError(),
                translationError = translationProblem.toFieldError(),
                canSave =
                    isLoaded && isValid && hasChanges(texts, partOfSpeech) && !saving.isActive && !isTranslationOutdated(texts),
                saveFailed = saving.hasFailed,
                dialog = saving.duplicate ?: WordFormDialog.DiscardChanges.takeIf { saving.afterDiscard != null },
                clearedCount = clearedCount,
                result = saving.result,
            )
        }

        /** Mientras se lee la palabra no hay nada que perder. */
        private fun hasChanges() = isLoaded.value && hasChanges(texts(), partOfSpeech.value)

        /** Los espacios de los extremos no cuentan: no se guardan. En una palabra nueva solo cuenta el texto. */
        private fun hasChanges(
            texts: Texts,
            partOfSpeech: PartOfSpeech?,
        ) = if (wordId == null) {
            texts.term.isNotBlank() || texts.translation.isNotBlank()
        } else {
            texts.term.trim() != savedState.get<String>(ORIGINAL_TERM) ||
                texts.translation.trim() != savedState.get<String>(ORIGINAL_TRANSLATION) ||
                partOfSpeech != savedState.get<PartOfSpeech>(ORIGINAL_PART_OF_SPEECH)
        }

        private data class Texts(
            val term: String,
            val translation: String,
        )

        private data class Saving(
            val isActive: Boolean = false,
            val hasFailed: Boolean = false,
            val duplicate: WordFormDialog.Duplicate? = null,
            /** Lo que se había pedido, a la espera de que se confirme que se descartan los cambios. */
            val afterDiscard: WordFormResult? = null,
            val result: WordFormResult? = null,
        )

        private companion object {
            const val PART_OF_SPEECH = "partOfSpeech"
            const val IS_LOADED = "isLoaded"

            // Lo último que puso una candidata. Sin traducción, la que hay es manual.
            const val AUTOMATIC_TRANSLATION = "automaticTranslation"
            const val AUTOMATIC_PART_OF_SPEECH = "automaticPartOfSpeech"

            // El término de la candidata.
            const val AUTOMATIC_TERM = "automaticTerm"

            // Cómo era la palabra al abrirla.
            const val ORIGINAL_TERM = "originalTerm"
            const val ORIGINAL_TRANSLATION = "originalTranslation"
            const val ORIGINAL_PART_OF_SPEECH = "originalPartOfSpeech"

            // Sigue activo: mientras el formulario se va, no se puede guardar otra vez.
            fun closing(result: WordFormResult) = Saving(isActive = true, result = result)

            fun TranslationResult.Success.toCandidates() =
                SuggestionsUi.Candidates(
                    items = candidates.toImmutableList(),
                    selectedIndex = null,
                    isOffline = source == TranslationSource.ON_DEVICE,
                )

            fun FailureReason.toSuggestions(): SuggestionsUi =
                when (this) {
                    FailureReason.OFFLINE_WITHOUT_MODEL -> SuggestionsUi.ManualOnly
                    FailureReason.UNAVAILABLE, FailureReason.INVALID_INPUT -> SuggestionsUi.Error
                }

            fun AddWordResult.toSaving(): Saving =
                when (this) {
                    is AddWordResult.Saved -> closing(WordFormResult.Close)

                    is AddWordResult.Duplicate -> Saving(duplicate = existing.toDialog())

                    // El motivo ya se ve en los campos.
                    is AddWordResult.Invalid -> Saving()

                    AddWordResult.Unexpected -> Saving(hasFailed = true)
                }

            fun UpdateWordResult.toSaving(): Saving =
                when (this) {
                    UpdateWordResult.Saved -> closing(WordFormResult.Close)
                    UpdateWordResult.NotFound -> closing(WordFormResult.WordDeleted)
                    is UpdateWordResult.Duplicate -> Saving(duplicate = existing.toDialog())
                    is UpdateWordResult.Invalid -> Saving()
                    UpdateWordResult.Unexpected -> Saving(hasFailed = true)
                }

            fun Word.toDialog() = WordFormDialog.Duplicate(existingId = id, term = term, translation = translation)

            /** Un campo vacío solo desactiva "Guardar". */
            fun FieldProblem?.toFieldError(): FieldError? =
                when (this) {
                    FieldProblem.TOO_LONG -> FieldError.TOO_LONG
                    FieldProblem.EMPTY, null -> null
                }
        }
    }
