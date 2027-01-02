package com.translateme.alvaro.domain.account

sealed interface PrepareAccountResult {
    /** Ya hay idioma activo, con su vocabulario en el dispositivo. */
    data object Ready : PrepareAccountResult

    data object NoLanguages : PrepareAccountResult

    /** Sin respuesta del servidor o con un error inesperado. Se puede repetir. */
    data object Failed : PrepareAccountResult
}
