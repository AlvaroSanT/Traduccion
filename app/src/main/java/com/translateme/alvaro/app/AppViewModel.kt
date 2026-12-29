package com.translateme.alvaro.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.translateme.alvaro.domain.account.AppState
import com.translateme.alvaro.domain.account.ObserveAppState
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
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
    ) : ViewModel() {
        val uiState: StateFlow<AppUiState> =
            observeAppState()
                .map { it.toUiState() }
                // El error ya está informado: se conserva lo que se veía. Si aún no se veía nada, el login.
                .catch { if (isLoading()) emit(AppUiState.SignedOut) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), AppUiState.Loading)

        private fun isLoading() = uiState.value == AppUiState.Loading

        private fun AppState.toUiState(): AppUiState =
            when (this) {
                AppState.SignedOut -> AppUiState.SignedOut
                AppState.NeedsLanguage -> AppUiState.NeedsLanguage
                AppState.Ready -> AppUiState.Ready
            }
    }
