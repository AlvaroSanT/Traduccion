package com.translateme.alvaro.data.common

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class CrashlyticsErrorReporterTest {
    private val recorded = mutableListOf<Throwable>()
    private val reporter = CrashlyticsErrorReporter(recorded::add)

    private val cause = IllegalArgumentException("valor: Schmetterling")
    private val error = IllegalStateException("no se ha guardado mariposa", cause)

    @Test
    fun `registra un error no fatal con el tipo y la traza de cada causa`() {
        reporter.report(error)

        val sent = recorded.single()
        assertEquals("java.lang.IllegalStateException", sent.message)
        assertArrayEquals(error.stackTrace, sent.stackTrace)
        assertEquals("java.lang.IllegalArgumentException", sent.cause!!.message)
        assertArrayEquals(cause.stackTrace, sent.cause!!.stackTrace)
    }

    @Test
    fun `nunca envia los mensajes, que pueden llevar terminos o traducciones`() {
        error.addSuppressed(IllegalStateException("mariposa"))

        reporter.report(error)

        val sent = recorded.single().stackTraceToString()
        assertFalse(sent, sent.contains("mariposa") || sent.contains("Schmetterling"))
    }
}
