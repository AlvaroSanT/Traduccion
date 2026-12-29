package com.translateme.alvaro.domain.account

/** Qué puede hacer el usuario ahora mismo. Decide qué se ve al abrir la app. */
sealed interface AppState {
    data object SignedOut : AppState

    data object NeedsLanguage : AppState

    data object Ready : AppState
}
