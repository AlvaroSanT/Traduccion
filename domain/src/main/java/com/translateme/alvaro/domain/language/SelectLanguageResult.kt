package com.translateme.alvaro.domain.language

sealed interface SelectLanguageResult {
    /** [downloadMegabytes] es lo que se empieza a descargar, más o menos. `null` si no falta nada o si no hay conexión. */
    data class Selected(
        val downloadMegabytes: Int?,
    ) : SelectLanguageResult

    data object Unexpected : SelectLanguageResult
}
