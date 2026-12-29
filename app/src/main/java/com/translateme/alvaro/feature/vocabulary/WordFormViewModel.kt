package com.translateme.alvaro.feature.vocabulary

import androidx.compose.foundation.text.input.TextFieldState
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.translateme.alvaro.domain.vocabulary.AddWord
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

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
class WordFormViewModel
    @Inject
    constructor(
        private val addWord: AddWord,
        private val savedState: SavedStateHandle,
    ) : ViewModel() {
        val termField = TextFieldState()
        val translationField = TextFieldState()

        val uiState: StateFlow<WordFormUiState> = MutableStateFlow(WordFormUiState())

        fun onEvent(event: WordFormEvent) = Unit
    }
