package com.translateme.alvaro.domain.account

/**
 * Trae al dispositivo lo que ya hay en una cuenta de Google la primera vez que se entra en él. No tener respuesta del
 * servidor es un resultado; cualquier otro fallo, una excepción.
 */
interface AccountDownloader {
    /**
     * Guarda los idiomas de la cuenta y devuelve los códigos de todos los del usuario, primero el último que eligió.
     * `null` si el servidor no responde: nunca se toma por una cuenta sin idiomas.
     */
    suspend fun downloadLanguages(userId: String): List<String>?

    /** Guarda las palabras de un idioma, si no se habían bajado ya. `false` si el servidor no responde. */
    suspend fun downloadVocabulary(
        userId: String,
        languageCode: String,
    ): Boolean

    /** Pide bajar los idiomas que falten. Vuelve enseguida: se bajan después, cuando haya red. */
    suspend fun scheduleRemaining(userId: String)
}
