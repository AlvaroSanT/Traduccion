package com.translateme.alvaro.app

import org.junit.rules.ExternalResource
import org.robolectric.RuntimeEnvironment

/**
 * Para los tests con el grafo de verdad. En un dispositivo, los proveedores de contenido de Firebase y ML Kit se
 * crean al arrancar; Robolectric no los crea hasta que alguien los pide.
 */
class FirebaseRule : ExternalResource() {
    override fun before() {
        createProvider("firebaseinitprovider")
        if (!isMlKitReady) createProvider("mlkitinitprovider")
        isMlKitReady = true
    }

    private fun createProvider(name: String) {
        val app = RuntimeEnvironment.getApplication()
        checkNotNull(app.contentResolver.acquireContentProviderClient("${app.packageName}.$name")).close()
    }

    private companion object {
        /** ML Kit dura lo que el proceso, y no deja iniciarlo dos veces. */
        var isMlKitReady = false
    }
}
