package com.translateme.alvaro.app

import androidx.compose.runtime.Composable

/** Elige la pila. Al cambiar de estado se sustituye entera: no se puede volver al login con atrás. */
@Composable
fun AppRoot(
    state: AppUiState,
    userMessages: UserMessages,
    onVocabularyLeft: () -> Unit,
) {
    when (state) {
        AppUiState.SignedOut -> LoginNavigation()

        AppUiState.Ready -> MainNavigation(userMessages, onVocabularyLeft = onVocabularyLeft)

        AppUiState.NeedsLanguage -> FirstLanguageNavigation()

        AppUiState.PreparingAccount -> PreparingAccountNavigation()

        AppUiState.Loading -> Unit
    }
}
