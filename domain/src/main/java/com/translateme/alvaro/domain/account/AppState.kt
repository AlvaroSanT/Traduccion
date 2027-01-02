package com.translateme.alvaro.domain.account

/** Qué puede hacer el usuario ahora mismo. Decide qué se ve al abrir la app. */
sealed interface AppState {
    data object SignedOut : AppState

    /** Una cuenta de Google de la que aún no se sabe si tiene idiomas, o cuyo vocabulario falta por bajar. */
    data object PreparingAccount : AppState

    data object NeedsLanguage : AppState

    data object Ready : AppState
}
