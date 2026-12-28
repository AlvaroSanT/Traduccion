package com.translateme.alvaro.app

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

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
    constructor() : ViewModel() {
        // Fijo hasta que US-23 lo calcule a partir de la sesión y el idioma activo.
        val uiState: StateFlow<AppUiState> = MutableStateFlow(AppUiState.Ready).asStateFlow()
    }
