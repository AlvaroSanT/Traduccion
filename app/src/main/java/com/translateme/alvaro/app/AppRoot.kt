package com.translateme.alvaro.app

import androidx.compose.runtime.Composable

/** Elige la pila. Al cambiar de estado se sustituye entera: no se puede volver al login con atrás. */
@Composable
fun AppRoot(
    state: AppUiState,
    userMessages: UserMessages,
) {
    when (state) {
        AppUiState.SignedOut -> LoginNavigation()

        AppUiState.Ready -> MainNavigation(userMessages)

        // Sus pilas llegan con sus pantallas: US-22 y US-30.
        AppUiState.Loading, AppUiState.PreparingAccount, AppUiState.NeedsLanguage -> Unit
    }
}
