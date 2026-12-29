package com.translateme.alvaro.data.common

import com.translateme.alvaro.domain.common.ErrorReporter

/** Registra errores no fatales. [record] es `recordException` de Crashlytics. */
internal class CrashlyticsErrorReporter(
    private val record: (Throwable) -> Unit,
) : ErrorReporter {
    override fun report(error: Throwable) = record(ReportedError(error))
}

/**
 * Copia de un error con su tipo y su traza, pero sin su mensaje:
 * el de una librería puede llevar un término o una traducción.
 */
private class ReportedError(
    original: Throwable,
) : Exception(original.javaClass.name, original.cause?.let(::ReportedError)) {
    init {
        stackTrace = original.stackTrace
    }
}
