package com.translateme.alvaro.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.translateme.alvaro.domain.account.AppState
import com.translateme.alvaro.domain.account.ObserveAppState
import com.translateme.alvaro.domain.common.ApplicationScope
import com.translateme.alvaro.domain.language.DownloadMissingModels
import com.translateme.alvaro.domain.vocabulary.ConfirmDeletions
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val STOP_TIMEOUT_MILLIS = 5_000L

/** Decide qué pila se ve. */
sealed interface AppUiState {
    data object Loading : AppUiState

    data object SignedOut : AppUiState

    data object PreparingAccount : AppUiState

    data object NeedsLanguage : AppUiState

    data object Ready : AppUiState
}

@HiltViewModel
class AppViewModel
    @Inject
    constructor(
        observeAppState: ObserveAppState,
        private val confirmDeletions: ConfirmDeletions,
        private val downloadMissingModels: DownloadMissingModels,
        @param:ApplicationScope private val applicationScope: CoroutineScope,
    ) : ViewModel() {
        val uiState: StateFlow<AppUiState> =
            observeAppState()
                .map { it.toUiState() }
                // El error ya está informado: se conserva lo que se veía. Si aún no se veía nada, el login.
                .catch { if (isLoading()) emit(AppUiState.SignedOut) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), AppUiState.Loading)

        /** Se ha salido de Vocabulario: ya no se puede deshacer lo borrado. */
        fun onVocabularyLeft() {
            applicationScope.launch { confirmDeletions() }
        }

        /** Puede haber cambiado el idioma del dispositivo, y con él, el de traducción. */
        fun onAppOpened() {
            applicationScope.launch { downloadMissingModels() }
        }

        private fun isLoading() = uiState.value == AppUiState.Loading

        private fun AppState.toUiState(): AppUiState =
            when (this) {
                AppState.SignedOut -> AppUiState.SignedOut
                AppState.PreparingAccount -> AppUiState.PreparingAccount
                AppState.NeedsLanguage -> AppUiState.NeedsLanguage
                AppState.Ready -> AppUiState.Ready
            }
    }
