package com.translateme.alvaro.domain.common

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.coroutines.cancellation.CancellationException

class UnexpectedErrorsTest {
    private val reporter = FakeErrorReporter()
    private val databaseError = IllegalStateException("disco lleno")

    @Test
    fun `sin errores devuelve el resultado y no informa`() =
        runTest {
            assertEquals("hecho", reporter.catchUnexpected({ "inesperado" }) { "hecho" })
            assertEquals(emptyList<Throwable>(), reporter.reported)
        }

    @Test
    fun `un error inesperado se informa una vez y se convierte en resultado`() =
        runTest {
            assertEquals("inesperado", reporter.catchUnexpected({ "inesperado" }) { throw databaseError })
            assertEquals(listOf<Throwable>(databaseError), reporter.reported)
        }

    @Test
    fun `D7 cancelar un caso de uso no informa y sigue cancelado`() =
        runTest {
            var result: String? = null
            val job = launch { result = reporter.catchUnexpected({ "inesperado" }) { awaitCancellation() } }
            runCurrent()

            job.cancel()
            job.join()

            assertTrue(job.isCancelled)
            assertEquals(null, result)
            assertEquals(emptyList<Throwable>(), reporter.reported)
        }

    @Test
    fun `un error en un Flow se informa y se relanza despues de los valores`() =
        runTest {
            val received = mutableListOf<Int>()
            val failing: Flow<Int> =
                flow {
                    emit(1)
                    throw databaseError
                }

            val thrown = runCatching { failing.reportUnexpected(reporter).collect { received += it } }.exceptionOrNull()

            assertEquals(listOf(1), received)
            assertSame(databaseError, thrown)
            assertEquals(listOf<Throwable>(databaseError), reporter.reported)
        }

    @Test
    fun `D7 cancelar un Flow no informa`() =
        runTest {
            val cancelled: Flow<Int> = flow { throw CancellationException("cancelado") }

            val thrown = runCatching { cancelled.reportUnexpected(reporter).toList() }.exceptionOrNull()

            assertTrue(thrown is CancellationException)
            assertEquals(emptyList<Throwable>(), reporter.reported)
        }
}
