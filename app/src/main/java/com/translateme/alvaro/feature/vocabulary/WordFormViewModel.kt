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
import com.translateme.alvaro.domain.translation.TranslateWord
import com.translateme.alvaro.domain.translation.TranslationCandidate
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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val STOP_TIMEOUT_MILLIS = 5_000L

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
    ) : SuggestionsUi

    data object NotFound : SuggestionsUi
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

        val uiState: StateFlow<WordFormUiState> =
            combine(snapshotFlow { texts() }, partOfSpeech, isLoaded, saving, clearedCount, ::uiStateOf)
                .stateIn(
                    viewModelScope,
                    SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    uiStateOf(texts(), partOfSpeech.value, isLoaded.value, saving.value, clearedCount.value),
                )

        init {
            // Tras la muerte del proceso ya están los campos, con lo que se hubiera cambiado.
            if (wordId != null && !isLoaded.value) load(wordId)
        }

        @AssistedFactory
        fun interface Factory {
            fun create(wordId: String?): WordFormViewModel
        }

        fun onEvent(event: WordFormEvent) =
            when (event) {
                WordFormEvent.TermImeDone -> {
                }

                is WordFormEvent.CandidateSelected -> {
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
                }
            }
        }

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
                saving.value = Saving()
                clearedCount.update { it + 1 }
            } else {
                saving.value = closing(result)
            }
        }

        private fun save() {
            if (saving.value.isActive) return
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
                canSave = isLoaded && isValid && hasChanges(texts, partOfSpeech) && !saving.isActive,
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

            // Cómo era la palabra al abrirla.
            const val ORIGINAL_TERM = "originalTerm"
            const val ORIGINAL_TRANSLATION = "originalTranslation"
            const val ORIGINAL_PART_OF_SPEECH = "originalPartOfSpeech"

            // Sigue activo: mientras el formulario se va, no se puede guardar otra vez.
            fun closing(result: WordFormResult) = Saving(isActive = true, result = result)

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
