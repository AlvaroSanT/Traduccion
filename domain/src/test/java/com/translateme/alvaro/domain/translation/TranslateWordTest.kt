package com.translateme.alvaro.domain.translation

import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.FakeConnectivity
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import com.translateme.alvaro.domain.translation.TranslationResult.Failure
import com.translateme.alvaro.domain.translation.TranslationResult.NotFound
import com.translateme.alvaro.domain.translation.TranslationResult.Success
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.util.Locale

class TranslateWordTest {
    private val accounts = FakeAccountRepository().apply { session.value = guestSession }
    private val languages = FakeLanguageRepository().apply { active.value = mapOf("guest" to "de") }
    private val house = TranslationCandidate("casa", PartOfSpeech.NOUN)
    private val online = FakeTranslator { Success(TranslationSource.ONLINE, listOf(house)) }
    private val offlineResult = Success(TranslationSource.ON_DEVICE, listOf(TranslationCandidate("casa", null)))
    private val onDevice = FakeTranslator { offlineResult }
    private val connectivity = FakeConnectivity()
    private val reporter = FakeErrorReporter()

    @Test
    fun `traduce el termino sin espacios del idioma activo al del dispositivo`() =
        runTest {
            assertEquals(Success(TranslationSource.ONLINE, listOf(house)), translateWord()(" Haus "))

            assertEquals(listOf(FakeTranslator.Request("Haus", "de", "es")), online.requests)
            assertEquals(emptyList<Any>(), onDevice.requests)
        }

    @Test
    fun `T7 un texto de 31 caracteres o vacio no es valido y no se llama a nadie`() =
        runTest {
            assertEquals(Failure(FailureReason.INVALID_INPUT), translateWord()("a".repeat(31)))
            assertEquals(Failure(FailureReason.INVALID_INPUT), translateWord()("  "))

            assertEquals(emptyList<Any>(), online.requests + onDevice.requests)
        }

    @Test
    fun `T11 se descartan las candidatas de mas de 30 caracteres`() =
        runTest {
            online.answer = { Success(TranslationSource.ONLINE, listOf(TranslationCandidate("a".repeat(35), null), house)) }

            assertEquals(Success(TranslationSource.ONLINE, listOf(house)), translateWord()("Haus"))
        }

    @Test
    fun `T12 si la unica candidata tiene mas de 30 caracteres no hay traduccion y no se usa ML Kit`() =
        runTest {
            online.answer = { Success(TranslationSource.ONLINE, listOf(TranslationCandidate("a".repeat(35), null))) }

            assertEquals(NotFound, translateWord()("Haus"))
            assertEquals(emptyList<Any>(), onDevice.requests)
        }

    @Test
    fun `si el Worker no encuentra traduccion o rechaza la entrada no se usa ML Kit`() =
        runTest {
            for (result in listOf(NotFound, Failure(FailureReason.INVALID_INPUT))) {
                online.answer = { result }
                assertEquals(result, translateWord()("Haus"))
            }

            assertEquals(emptyList<Any>(), onDevice.requests)
        }

    @Test
    fun `si el Worker no puede se usa ML Kit`() =
        runTest {
            online.answer = { Failure(FailureReason.UNAVAILABLE) }

            assertEquals(offlineResult, translateWord()("Haus"))
            assertEquals(listOf(FakeTranslator.Request("Haus", "de", "es")), onDevice.requests)
        }

    @Test
    fun `sin red no se llama al Worker`() =
        runTest {
            connectivity.connected = false

            assertEquals(offlineResult, translateWord()("Haus"))
            assertEquals(emptyList<Any>(), online.requests)
        }

    @Test
    fun `si ML Kit tampoco puede, el motivo depende de si hay red`() =
        runTest {
            online.answer = { Failure(FailureReason.UNAVAILABLE) }
            onDevice.answer = { Failure(FailureReason.UNAVAILABLE) }

            assertEquals(Failure(FailureReason.UNAVAILABLE), translateWord()("Haus"))
            connectivity.connected = false
            assertEquals(Failure(FailureReason.OFFLINE_WITHOUT_MODEL), translateWord()("Haus"))
        }

    @Test
    fun `un error inesperado del Worker se informa y se usa ML Kit`() =
        runTest {
            val error = IllegalStateException()
            online.answer = { throw error }

            assertEquals(offlineResult, translateWord()("Haus"))
            assertEquals(listOf<Throwable>(error), reporter.reported)
        }

    @Test
    fun `un error inesperado de ML Kit se informa`() =
        runTest {
            val error = IllegalStateException()
            connectivity.connected = false
            onDevice.answer = { throw error }

            assertEquals(Failure(FailureReason.UNAVAILABLE), translateWord()("Haus"))
            assertEquals(listOf<Throwable>(error), reporter.reported)
        }

    @Test
    fun `cancelar no usa ML Kit ni informa de ningun error`() {
        online.answer = { throw CancellationException() }

        assertThrows(CancellationException::class.java) { runTest { translateWord()("Haus") } }
        assertEquals(emptyList<Any>(), onDevice.requests)
        assertEquals(emptyList<Throwable>(), reporter.reported)
    }

    private fun translateWord() =
        TranslateWord(accounts, languages, online, onDevice, connectivity, { Locale.forLanguageTag("es-ES") }, reporter)
}
