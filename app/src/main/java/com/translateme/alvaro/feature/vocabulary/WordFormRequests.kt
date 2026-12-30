package com.translateme.alvaro.feature.vocabulary

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect

/** Lleva al formulario abierto lo que se pide fuera de él, para que pregunte antes de perder los cambios. */
class WordFormRequests {
    private var handler: ((WordFormEvent) -> Unit)? = null

    /** Devuelve `false` si no hay ningún formulario que lo atienda. */
    fun send(event: WordFormEvent): Boolean {
        val current = handler ?: return false
        current(event)
        return true
    }

    @Composable
    internal fun Handle(onEvent: (WordFormEvent) -> Unit) =
        DisposableEffect(this, onEvent) {
            handler = onEvent
            // Al cambiar de palabra, el formulario nuevo puede haberse puesto ya.
            onDispose { if (handler === onEvent) handler = null }
        }
}
