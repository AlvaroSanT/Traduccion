package com.translateme.alvaro.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.translateme.alvaro.domain.account.ObserveSession
import com.translateme.alvaro.domain.common.ApplicationScope
import com.translateme.alvaro.domain.common.WriteResult
import com.translateme.alvaro.domain.vocabulary.DeleteActiveVocabulary
import com.translateme.alvaro.domain.vocabulary.ObserveVocabulary
import com.translateme.alvaro.ui.components.InterfaceLocale
import com.translateme.alvaro.ui.components.LanguageUi
import com.translateme.alvaro.ui.components.languageUi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val STOP_TIMEOUT_MILLIS = 5_000L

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
    val dialog: SettingsDialog? = null,
    val message: SettingsMessage? = null,
)

enum class SettingsDialog { DELETE_VOCABULARY }

enum class SettingsMessage { VOCABULARY_DELETED, UNEXPECTED_ERROR }

sealed interface SettingsEvent {
    data object DeleteVocabularyClicked : SettingsEvent

    data object DeleteVocabularyConfirmed : SettingsEvent

    data object LinkGoogleClicked : SettingsEvent

    data object SignOutClicked : SettingsEvent

    data object DialogDismissed : SettingsEvent

    data object MessageConsumed : SettingsEvent
}

@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        version: AppVersion,
        observeSession: ObserveSession,
        observeVocabulary: ObserveVocabulary,
        private val deleteActiveVocabulary: DeleteActiveVocabulary,
        private val interfaceLocale: InterfaceLocale,
        @param:ApplicationScope private val applicationScope: CoroutineScope,
    ) : ViewModel() {
        private val initialState = SettingsUiState(versionName = version.name, versionCode = version.code)
        private val dialog = MutableStateFlow<SettingsDialog?>(null)
        private val message = MutableStateFlow<SettingsMessage?>(null)

        // Si uno falla, ya está informado: se avisa y se conserva lo que se veía, también lo del otro.
        private val isGuest =
            observeSession()
                .map { it?.isGuest == true }
                .catch { message.value = SettingsMessage.UNEXPECTED_ERROR }
                // `catch` deja pasar el error si llega mientras `combine` tiene la emisión en espera: así nunca espera.
                .conflate()
                .onStart { emit(uiState.value.isGuest) }

        private val vocabulary =
            observeVocabulary()
                .map { ActiveVocabulary(languageUi(it.languageCode, interfaceLocale.get()), it.words.size) }
                .catch { message.value = SettingsMessage.UNEXPECTED_ERROR }
                .conflate()
                .onStart { emit(uiState.value.let { ActiveVocabulary(it.language, it.wordCount) }) }

        val uiState: StateFlow<SettingsUiState> =
            combine(isGuest, vocabulary, dialog, message) { isGuest, vocabulary, dialog, message ->
                initialState.copy(
                    language = vocabulary.language,
                    wordCount = vocabulary.wordCount,
                    isGuest = isGuest,
                    dialog = dialog,
                    message = message,
                )
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), initialState)

        fun onEvent(event: SettingsEvent) =
            when (event) {
                SettingsEvent.DeleteVocabularyClicked -> dialog.value = SettingsDialog.DELETE_VOCABULARY

                SettingsEvent.DeleteVocabularyConfirmed -> deleteVocabulary()

                SettingsEvent.DialogDismissed -> dialog.value = null

                SettingsEvent.MessageConsumed -> message.value = null

                // Cada acción llega con su historia: US-26, y US-24 y US-25.
                SettingsEvent.LinkGoogleClicked, SettingsEvent.SignOutClicked -> Unit
            }

        /** Ya se ha confirmado: salir de la pantalla no lo cancela. */
        private fun deleteVocabulary() {
            dialog.value = null
            applicationScope.launch {
                message.value =
                    when (deleteActiveVocabulary()) {
                        WriteResult.Done -> SettingsMessage.VOCABULARY_DELETED
                        WriteResult.Unexpected -> SettingsMessage.UNEXPECTED_ERROR
                    }
            }
        }

        private data class ActiveVocabulary(
            /** `null` hasta que se conoce. */
            val language: LanguageUi?,
            val wordCount: Int,
        )
    }
