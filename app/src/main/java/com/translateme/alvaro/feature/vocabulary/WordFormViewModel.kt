package com.translateme.alvaro.feature.vocabulary

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.SavedStateHandleSaveableApi
import androidx.lifecycle.viewmodel.compose.saveable
import com.translateme.alvaro.domain.common.WriteResult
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
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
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
    val termError: FieldError? = null,
    val translationError: FieldError? = null,
    val canSave: Boolean = false,
    /** Texto de error encima de "Guardar". */
    val saveFailed: Boolean = false,
    val dialog: WordFormDialog? = null,
    /** La `Route` lo cumple y lo confirma con [WordFormEvent.ResultConsumed]. */
    val result: WordFormResult? = null,
)

enum class FieldError { TOO_LONG }

sealed interface WordFormDialog {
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

    data class OpenWord(
        val id: String,
    ) : WordFormResult
}

sealed interface WordFormEvent {
    data class PartOfSpeechToggled(
        val value: PartOfSpeech,
    ) : WordFormEvent

    data object SaveClicked : WordFormEvent

    /** Solo al editar. */
    data object DeleteClicked : WordFormEvent

    /** La X, atrás o deslizar el sheet. */
    data object CloseRequested : WordFormEvent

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
        private val savedState: SavedStateHandle,
    ) : ViewModel() {
        val termField = savedState.saveable("term", saver = TextFieldState.Saver, init = ::TextFieldState)
        val translationField = savedState.saveable("translation", saver = TextFieldState.Saver, init = ::TextFieldState)
        private val partOfSpeech = savedState.getStateFlow<PartOfSpeech?>(PART_OF_SPEECH, null)
        private val isLoaded = savedState.getStateFlow(IS_LOADED, wordId == null)
        private val saving = MutableStateFlow(Saving())

        val uiState: StateFlow<WordFormUiState> =
            combine(snapshotFlow { texts() }, partOfSpeech, isLoaded, saving, ::uiStateOf)
                .stateIn(
                    viewModelScope,
                    SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    uiStateOf(texts(), partOfSpeech.value, isLoaded.value, saving.value),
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
                    // Si se está guardando, ya se cerrará al terminar.
                    saving.update { if (it.isActive) it else it.copy(result = WordFormResult.Close) }
                }

                WordFormEvent.OpenDuplicateClicked -> {
                    // Sigue activo: mientras se abre la otra palabra, aquí no se guarda nada.
                    saving.update { current ->
                        current.duplicate?.let { Saving(isActive = true, result = WordFormResult.OpenWord(it.existingId)) } ?: current
                    }
                }

                WordFormEvent.DialogDismissed -> {
                    saving.update { it.copy(duplicate = null) }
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
                dialog = saving.duplicate,
                result = saving.result,
            )
        }

        /** Los espacios de los extremos no cuentan: no se guardan. Una palabra nueva no tiene original y siempre los tiene. */
        private fun hasChanges(
            texts: Texts,
            partOfSpeech: PartOfSpeech?,
        ) = texts.term.trim() != savedState.get<String>(ORIGINAL_TERM) ||
            texts.translation.trim() != savedState.get<String>(ORIGINAL_TRANSLATION) ||
            partOfSpeech != savedState.get<PartOfSpeech>(ORIGINAL_PART_OF_SPEECH)

        private data class Texts(
            val term: String,
            val translation: String,
        )

        private data class Saving(
            val isActive: Boolean = false,
            val hasFailed: Boolean = false,
            val duplicate: WordFormDialog.Duplicate? = null,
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
