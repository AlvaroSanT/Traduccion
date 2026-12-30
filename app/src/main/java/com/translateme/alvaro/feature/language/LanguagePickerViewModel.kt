package com.translateme.alvaro.feature.language

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.translateme.alvaro.domain.common.normalizeForSearch
import com.translateme.alvaro.domain.language.GetAvailableLanguages
import com.translateme.alvaro.domain.language.ObserveStudyLanguages
import com.translateme.alvaro.domain.language.SelectLanguageResult
import com.translateme.alvaro.domain.language.SelectStudyLanguage
import com.translateme.alvaro.domain.language.StudyLanguage
import com.translateme.alvaro.ui.components.InterfaceLocale
import com.translateme.alvaro.ui.components.LanguageUi
import com.translateme.alvaro.ui.components.languageUi
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.Collator
import java.util.Locale

private const val STOP_TIMEOUT_MILLIS = 5_000L

data class StudyLanguageUi(
    val language: LanguageUi,
    val wordCount: Int,
    val isActive: Boolean,
)

/** De cada sección, los que coinciden con la búsqueda. Hasta conocer los idiomas del usuario, ninguno. */
data class LanguagePickerUiState(
    val isFirstTime: Boolean,
    /** La primera vez no hay. */
    val myLanguages: ImmutableList<StudyLanguageUi> = persistentListOf(),
    /** Todos menos los de [myLanguages]. */
    val allLanguages: ImmutableList<LanguageUi> = persistentListOf(),
    val hasNoResults: Boolean = false,
    /** Ya se ha elegido: la pantalla se cierra. */
    val isFinished: Boolean = false,
    val showUnexpectedError: Boolean = false,
)

sealed interface LanguagePickerEvent {
    data class LanguageSelected(
        val code: String,
    ) : LanguagePickerEvent

    data object FinishConsumed : LanguagePickerEvent

    data object UnexpectedErrorConsumed : LanguagePickerEvent
}

@HiltViewModel(assistedFactory = LanguagePickerViewModel.Factory::class)
class LanguagePickerViewModel
    @AssistedInject
    constructor(
        @Assisted private val isFirstTime: Boolean,
        private val observeStudyLanguages: ObserveStudyLanguages,
        private val getAvailableLanguages: GetAvailableLanguages,
        private val selectStudyLanguage: SelectStudyLanguage,
        private val interfaceLocale: InterfaceLocale,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(isFirstTime: Boolean): LanguagePickerViewModel
        }

        val searchField = TextFieldState()
        private val showUnexpectedError = MutableStateFlow(false)
        private val isFinished = MutableStateFlow(false)
        private var isSelecting = false

        val uiState: StateFlow<LanguagePickerUiState> =
            flow {
                // Se leen al volver a la pantalla, por si ha cambiado el idioma del dispositivo.
                val locale = interfaceLocale.get()
                val query = snapshotFlow { searchField.text.toString() }
                emitAll(
                    combine(sections(locale), query) { sections, text -> sections?.toUiState(text, locale) ?: uiState.value }
                        .combine(isFinished) { state, finished -> state.copy(isFinished = finished) }
                        .combine(showUnexpectedError) { state, showError -> state.copy(showUnexpectedError = showError) },
                )
            }.stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialState(),
            )

        fun onEvent(event: LanguagePickerEvent) {
            when (event) {
                is LanguagePickerEvent.LanguageSelected -> select(event.code)
                LanguagePickerEvent.FinishConsumed -> isFinished.value = false
                LanguagePickerEvent.UnexpectedErrorConsumed -> showUnexpectedError.value = false
            }
        }

        private fun select(code: String) {
            if (isSelecting) return
            isSelecting = true
            showUnexpectedError.value = false
            viewModelScope.launch {
                when (selectStudyLanguage(code)) {
                    // Se siguen ignorando los toques mientras la pantalla se va.
                    SelectLanguageResult.Selected -> {
                        isFinished.value = true
                    }

                    SelectLanguageResult.Unexpected -> {
                        isSelecting = false
                        showUnexpectedError.value = true
                    }
                }
            }
        }

        private fun initialState(): LanguagePickerUiState {
            val locale = interfaceLocale.get()
            return if (isFirstTime) sections(emptyList(), locale).toUiState(query = "", locale) else LanguagePickerUiState(isFirstTime)
        }

        /** Empieza con `null`: hasta conocer los idiomas del usuario se conserva lo que se veía. */
        private fun sections(locale: Locale): Flow<Sections?> =
            if (isFirstTime) {
                flowOf(sections(emptyList(), locale))
            } else {
                observeStudyLanguages()
                    .map<List<StudyLanguage>, Sections?> { sections(it, locale) }
                    // El error ya está informado: se avisa y se conserva lo que se veía.
                    .catch { showUnexpectedError.value = true }
                    // `catch` deja pasar el error si llega mientras `combine` tiene la emisión en espera: así nunca espera.
                    .conflate()
                    .onStart { emit(null) }
            }

        private fun sections(
            studyLanguages: List<StudyLanguage>,
            locale: Locale,
        ): Sections {
            val byName = compareBy<LanguageUi, String>(Collator.getInstance(locale)) { it.displayName }
            val others = getAvailableLanguages() - studyLanguages.map { it.code }.toSet()
            return Sections(
                mine =
                    studyLanguages
                        .map { StudyLanguageUi(languageUi(it.code, locale), it.wordCount, it.isActive) }
                        .sortedWith(compareBy(byName) { it.language }),
                others = others.map { languageUi(it, locale) }.sortedWith(byName),
            )
        }

        private fun Sections.toUiState(
            query: String,
            locale: Locale,
        ): LanguagePickerUiState {
            val normalizedQuery = normalizeForSearch(query, locale)

            fun LanguageUi.matches() = normalizedQuery in normalizeForSearch(displayName, locale)
            val myMatches = mine.filter { it.language.matches() }.toImmutableList()
            val otherMatches = others.filter { it.matches() }.toImmutableList()
            return LanguagePickerUiState(isFirstTime, myMatches, otherMatches, myMatches.isEmpty() && otherMatches.isEmpty())
        }

        /** Las dos secciones enteras, en orden alfabético. */
        private class Sections(
            val mine: List<StudyLanguageUi>,
            val others: List<LanguageUi>,
        )
    }
