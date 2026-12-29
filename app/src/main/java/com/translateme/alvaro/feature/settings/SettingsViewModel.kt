package com.translateme.alvaro.feature.settings

import androidx.lifecycle.ViewModel
import com.translateme.alvaro.ui.components.LanguageUi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

data class AppVersion(
    val name: String,
    val code: Long,
)

/** Sin [language] o con [wordCount] a cero, no hay vocabulario que borrar. */
data class SettingsUiState(
    val language: LanguageUi? = null,
    val wordCount: Int = 0,
    val isGuest: Boolean = false,
    val versionName: String = "",
    val versionCode: Long = 0,
)

sealed interface SettingsEvent {
    data object DeleteVocabularyClicked : SettingsEvent

    data object LinkGoogleClicked : SettingsEvent

    data object SignOutClicked : SettingsEvent
}

@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        version: AppVersion,
    ) : ViewModel() {
        // Sin sesión ni idioma activo hasta US-23 y US-30: de momento solo cambia la versión.
        val uiState: StateFlow<SettingsUiState> =
            MutableStateFlow(SettingsUiState(versionName = version.name, versionCode = version.code)).asStateFlow()

        fun onEvent(event: SettingsEvent) =
            when (event) {
                // Cada acción llega con su historia: US-49, US-26, y US-24 y US-25.
                SettingsEvent.DeleteVocabularyClicked, SettingsEvent.LinkGoogleClicked, SettingsEvent.SignOutClicked -> Unit
            }
    }
