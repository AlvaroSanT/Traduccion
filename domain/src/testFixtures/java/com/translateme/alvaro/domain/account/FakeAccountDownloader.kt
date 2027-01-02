package com.translateme.alvaro.domain.account

/** [languages] son los de la cuenta, primero el último elegido; `null`, si el servidor no responde. */
class FakeAccountDownloader(
    var languages: List<String>? = emptyList(),
) : AccountDownloader {
    /** Los idiomas cuyo vocabulario se ha pedido, una vez por petición. */
    val downloads = mutableListOf<String>()

    /** De quién se ha pedido bajar los demás idiomas. */
    val scheduled = mutableListOf<String>()

    /** Cuántas veces se han consultado los idiomas. */
    var checks = 0
        private set
    var onCheck: suspend () -> Unit = {}

    /** Responde a cada descarga de vocabulario. */
    var onDownload: suspend () -> Boolean = { true }

    override suspend fun downloadLanguages(userId: String): List<String>? {
        checks++
        onCheck()
        return languages
    }

    override suspend fun downloadVocabulary(
        userId: String,
        languageCode: String,
    ): Boolean {
        downloads += languageCode
        return onDownload()
    }

    override suspend fun scheduleRemaining(userId: String) {
        scheduled += userId
    }
}
