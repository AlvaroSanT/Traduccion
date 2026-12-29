package com.translateme.alvaro.domain.common

/** Avisa al desarrollador de un error que la app ha controlado. */
interface ErrorReporter {
    fun report(error: Throwable)
}
