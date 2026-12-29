package com.translateme.alvaro.app

import org.junit.rules.ExternalResource
import org.robolectric.RuntimeEnvironment

/**
 * Para los tests con el grafo de verdad. En un dispositivo, el proveedor de contenido de Firebase se crea al
 * arrancar; Robolectric no lo crea hasta que alguien lo pide.
 */
class FirebaseRule : ExternalResource() {
    override fun before() {
        val app = RuntimeEnvironment.getApplication()
        checkNotNull(app.contentResolver.acquireContentProviderClient("${app.packageName}.firebaseinitprovider")).close()
    }
}
