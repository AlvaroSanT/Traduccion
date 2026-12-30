package com.translateme.alvaro

import android.os.Looper
import org.junit.rules.ExternalResource
import org.robolectric.Shadows.shadowOf

/**
 * Al cerrarse la pantalla, Compose puede dejar trabajo en el hilo principal. Robolectric lo tira, pero Compose lo sigue
 * esperando, y los tests siguientes que no usan una regla de Compose se quedan sin pintar. Va por fuera de la regla de
 * Compose (`order = 0`), para que ese trabajo termine cuando ya se ha cerrado.
 */
class IdleMainLooperRule : ExternalResource() {
    override fun after() = shadowOf(Looper.getMainLooper()).idle()
}
