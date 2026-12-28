package com.translateme.alvaro.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf

/** Lleva a la pantalla los intentos de cerrar su contenedor: deslizar el sheet, tocar fuera o atrás. */
class CloseRequests {
    internal var handler: (() -> Unit)? = null

    /** Devuelve `false` si la pantalla no ha puesto [OnCloseRequest]. */
    fun send(): Boolean {
        val current = handler ?: return false
        current()
        return true
    }
}

/** Es nulo si el contenedor no se cierra con gestos, como el panel de detalle. */
val LocalCloseRequests = staticCompositionLocalOf<CloseRequests?> { null }

/** Con esto, el contenedor no se cierra solo: pide permiso a [onRequest] y sigue abierto hasta que se quita la clave. */
@Composable
fun OnCloseRequest(onRequest: () -> Unit) {
    val requests = LocalCloseRequests.current ?: return
    val currentOnRequest by rememberUpdatedState(onRequest)
    DisposableEffect(requests) {
        requests.handler = { currentOnRequest() }
        onDispose { requests.handler = null }
    }
}
