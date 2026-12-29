package com.translateme.alvaro.feature.vocabulary

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.SavedStateHandleSaveableApi
import androidx.lifecycle.viewmodel.compose.saveable
import com.translateme.alvaro.domain.vocabulary.AddWord
import com.translateme.alvaro.domain.vocabulary.AddWordResult
import com.translateme.alvaro.domain.vocabulary.FieldProblem
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import com.translateme.alvaro.domain.vocabulary.WordRules
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val STOP_TIMEOUT_MILLIS = 5_000L

data class WordFormUiState(
    val partOfSpeech: PartOfSpeech? = null,
    val termError: FieldError? = null,
    val translationError: FieldError? = null,
    val canSave: Boolean = false,
    /** Texto de error encima de "Guardar". */
    val saveFailed: Boolean = false,
    /** La `Route` lo cumple y lo confirma con [WordFormEvent.ResultConsumed]. */
    val result: WordFormResult? = null,
)

enum class FieldError { TOO_LONG }

sealed interface WordFormResult {
    data object Close : WordFormResult
}

sealed interface WordFormEvent {
    data class PartOfSpeechToggled(
        val value: PartOfSpeech,
    ) : WordFormEvent

    data object SaveClicked : WordFormEvent

    /** La X, atrás o deslizar el sheet. */
    data object CloseRequested : WordFormEvent

    data object ResultConsumed : WordFormEvent
}

@HiltViewModel
@OptIn(SavedStateHandleSaveableApi::class)
class WordFormViewModel
    @Inject
    constructor(
        private val addWord: AddWord,
        private val savedState: SavedStateHandle,
    ) : ViewModel() {
        val termField = savedState.saveable("term", saver = TextFieldState.Saver, init = ::TextFieldState)
        val translationField = savedState.saveable("translation", saver = TextFieldState.Saver, init = ::TextFieldState)
        private val partOfSpeech = savedState.getStateFlow<PartOfSpeech?>(PART_OF_SPEECH, null)
        private val saving = MutableStateFlow(Saving())

        val uiState: StateFlow<WordFormUiState> =
            combine(snapshotFlow { problems() }, partOfSpeech, saving, ::uiStateOf)
                .stateIn(
                    viewModelScope,
                    SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                    uiStateOf(problems(), partOfSpeech.value, saving.value),
                )

        fun onEvent(event: WordFormEvent) =
            when (event) {
                is WordFormEvent.PartOfSpeechToggled -> {
                    savedState[PART_OF_SPEECH] = event.value.takeIf { it != partOfSpeech.value }
                }

                WordFormEvent.SaveClicked -> {
                    save()
                }

                WordFormEvent.CloseRequested -> {
                    // Si se está guardando, ya se cerrará al terminar.
                    saving.update { if (it.isActive) it else it.copy(result = WordFormResult.Close) }
                }

                WordFormEvent.ResultConsumed -> {
                    saving.update { it.copy(result = null) }
                }
            }

        private fun save() {
            if (saving.value.isActive) return
            saving.value = Saving(isActive = true)
            viewModelScope.launch {
                saving.value =
                    when (addWord(termField.text.toString(), translationField.text.toString(), partOfSpeech.value)) {
                        // Sigue activo: mientras el formulario se va, no se puede guardar otra vez.
                        is AddWordResult.Saved -> Saving(isActive = true, result = WordFormResult.Close)

                        // El motivo ya se ve en los campos.
                        is AddWordResult.Invalid -> Saving()

                        AddWordResult.Unexpected -> Saving(hasFailed = true)
                    }
            }
        }

        private fun problems() =
            Problems(WordRules.validate(termField.text.toString()), WordRules.validate(translationField.text.toString()))

        private data class Problems(
            val term: FieldProblem?,
            val translation: FieldProblem?,
        )

        private data class Saving(
            val isActive: Boolean = false,
            val hasFailed: Boolean = false,
            val result: WordFormResult? = null,
        )

        private companion object {
            const val PART_OF_SPEECH = "partOfSpeech"

            fun uiStateOf(
                problems: Problems,
                partOfSpeech: PartOfSpeech?,
                saving: Saving,
            ) = WordFormUiState(
                partOfSpeech = partOfSpeech,
                termError = problems.term.toFieldError(),
                translationError = problems.translation.toFieldError(),
                canSave = problems == Problems(null, null) && !saving.isActive,
                saveFailed = saving.hasFailed,
                result = saving.result,
            )

            /** Un campo vacío solo desactiva "Guardar". */
            fun FieldProblem?.toFieldError(): FieldError? =
                when (this) {
                    FieldProblem.TOO_LONG -> FieldError.TOO_LONG
                    FieldProblem.EMPTY, null -> null
                }
        }
    }
