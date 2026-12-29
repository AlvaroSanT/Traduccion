package com.translateme.alvaro.feature.language

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.translateme.alvaro.domain.common.normalizeForSearch
import com.translateme.alvaro.domain.language.GetAvailableLanguages
import com.translateme.alvaro.domain.language.SelectLanguageResult
import com.translateme.alvaro.domain.language.SelectStudyLanguage
import com.translateme.alvaro.ui.components.LanguageUi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.Collator
import java.util.Locale
import javax.inject.Inject

private const val STOP_TIMEOUT_MILLIS = 5_000L

/** El idioma en el que se ven los textos de la app. No es el del dispositivo si la app no está traducida a él. */
fun interface InterfaceLocale {
    fun get(): Locale
}

data class LanguagePickerUiState(
    /** Los que coinciden con la búsqueda. */
    val allLanguages: ImmutableList<LanguageUi> = persistentListOf(),
    val hasNoResults: Boolean = false,
    val showUnexpectedError: Boolean = false,
)

sealed interface LanguagePickerEvent {
    data class LanguageSelected(
        val code: String,
    ) : LanguagePickerEvent

    data object UnexpectedErrorConsumed : LanguagePickerEvent
}

@HiltViewModel
class LanguagePickerViewModel
    @Inject
    constructor(
        private val getAvailableLanguages: GetAvailableLanguages,
        private val selectStudyLanguage: SelectStudyLanguage,
        private val interfaceLocale: InterfaceLocale,
    ) : ViewModel() {
        val searchField = TextFieldState()
        private val showUnexpectedError = MutableStateFlow(false)
        private var isSelecting = false

        val uiState: StateFlow<LanguagePickerUiState> =
            flow {
                // Se leen al volver a la pantalla, por si ha cambiado el idioma del dispositivo.
                val locale = interfaceLocale.get()
                val languages = availableLanguages(locale)
                emitAll(
                    combine(snapshotFlow { searchField.text.toString() }, showUnexpectedError) { query, showError ->
                        val matches = languages.matching(query, locale)
                        LanguagePickerUiState(matches.toImmutableList(), hasNoResults = matches.isEmpty(), showUnexpectedError = showError)
                    },
                )
            }.stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                LanguagePickerUiState(availableLanguages(interfaceLocale.get()).toImmutableList()),
            )

        fun onEvent(event: LanguagePickerEvent) {
            when (event) {
                is LanguagePickerEvent.LanguageSelected -> select(event.code)
                LanguagePickerEvent.UnexpectedErrorConsumed -> showUnexpectedError.value = false
            }
        }

        private fun select(code: String) {
            if (isSelecting) return
            isSelecting = true
            showUnexpectedError.value = false
            viewModelScope.launch {
                when (selectStudyLanguage(code)) {
                    // Se siguen ignorando los toques: al haber idioma activo, la raíz sustituye la pantalla.
                    SelectLanguageResult.Selected -> {}

                    SelectLanguageResult.Unexpected -> {
                        isSelecting = false
                        showUnexpectedError.value = true
                    }
                }
            }
        }

        private fun availableLanguages(locale: Locale): List<LanguageUi> =
            getAvailableLanguages()
                .map { LanguageUi(it, displayName(it, locale)) }
                .sortedWith(compareBy(Collator.getInstance(locale)) { it.displayName })

        /** En español, los nombres de los idiomas van en minúscula. */
        private fun displayName(
            code: String,
            locale: Locale,
        ): String =
            Locale.forLanguageTag(code).getDisplayLanguage(locale).replaceFirstChar {
                if (it.isLowerCase()) it.titlecase(locale) else it.toString()
            }

        private fun List<LanguageUi>.matching(
            query: String,
            locale: Locale,
        ): List<LanguageUi> {
            val normalizedQuery = normalizeForSearch(query, locale)
            return filter { normalizedQuery in normalizeForSearch(it.displayName, locale) }
        }
    }
