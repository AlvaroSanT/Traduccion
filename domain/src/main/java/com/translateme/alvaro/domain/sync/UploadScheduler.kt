package com.translateme.alvaro.domain.sync

/** Pide que se suba a la cuenta lo que el usuario tenga sin subir. */
fun interface UploadScheduler {
    /** Vuelve enseguida: se sube después, cuando haya red. De un invitado no se sube nada. */
    suspend fun schedule(userId: String)
}
