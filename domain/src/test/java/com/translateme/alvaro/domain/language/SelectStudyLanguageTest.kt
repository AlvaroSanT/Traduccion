package com.translateme.alvaro.domain.language

import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.FakeConnectivity
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.language.FakeLanguageRepository.Selection
import com.translateme.alvaro.domain.vocabulary.FakeVocabularyRepository
import com.translateme.alvaro.domain.vocabulary.newWord
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale

class SelectStudyLanguageTest {
    private val now = Instant.parse("2026-01-02T10:00:00Z")
    private val accounts = FakeAccountRepository().apply { session.value = guestSession }
    private val languages = FakeLanguageRepository()
    private val vocabulary = FakeVocabularyRepository()
    private val models = FakeModelRepository()
    private val connectivity = FakeConnectivity()
    private val reporter = FakeErrorReporter()
    private var device = "es-ES"
    private val selectStudyLanguage =
        SelectStudyLanguage(
            accounts,
            languages,
            vocabulary,
            models,
            connectivity,
            { Locale.forLanguageTag(device) },
            Clock.fixed(now, ZoneOffset.UTC),
            reporter,
        )

    @Test
    fun `el idioma elegido pasa a ser el activo del usuario de la sesion`() =
        runTest {
            models.downloaded = setOf("de", "es")

            assertEquals(SelectLanguageResult.Selected(downloadMegabytes = null), selectStudyLanguage("de"))

            assertEquals(listOf(Selection("guest", "de", now)), languages.selections)
        }

    @Test
    fun `al cambiar de idioma los borrados pendientes son definitivos`() =
        runTest {
            vocabulary.addWord("guest", newWord("1", "de", "Umweg", "rodeo", null, Locale.forLanguageTag("es"), now))
            vocabulary.markForDeletion("guest", "1", now)

            selectStudyLanguage("fr")

            assertEquals(0, vocabulary.observePendingDeletionCount("guest").first())
            vocabulary.undoDeletions("guest")
            assertNull(vocabulary.getWord("guest", "1"))
        }

    @Test
    fun `elegir el que ya es el activo no cambia nada`() =
        runTest {
            languages.active.value = mapOf("guest" to "de")

            assertEquals(SelectLanguageResult.Selected(downloadMegabytes = null), selectStudyLanguage("de"))

            assertEquals(emptyList<Selection>(), languages.selections)
            assertEquals(emptyList<Pair<String, String>>(), models.downloads)
        }

    @Test
    fun `C4 el primer idioma descarga dos modelos, unos 60 MB`() =
        runTest {
            assertEquals(SelectLanguageResult.Selected(downloadMegabytes = 60), selectStudyLanguage("de"))

            assertEquals(listOf("de" to "es"), models.downloads)
        }

    @Test
    fun `C5 el segundo idioma descarga solo el suyo, unos 30 MB`() =
        runTest {
            selectStudyLanguage("de")
            models.downloaded = setOf("en", "de", "es")

            assertEquals(SelectLanguageResult.Selected(downloadMegabytes = 30), selectStudyLanguage("fr"))

            assertEquals(listOf("de" to "es", "fr" to "es"), models.downloads)
        }

    @Test
    fun `el ingles no cuenta, ni para estudiarlo ni para traducir a el`() =
        runTest {
            assertEquals(SelectLanguageResult.Selected(downloadMegabytes = 30), selectStudyLanguage("en"))
            device = "eu-ES"
            assertEquals(SelectLanguageResult.Selected(downloadMegabytes = 30), selectStudyLanguage("de"))
        }

    @Test
    fun `sin conexion la descarga queda pedida, pero no se dice que haya empezado`() =
        runTest {
            connectivity.connected = false

            assertEquals(SelectLanguageResult.Selected(downloadMegabytes = null), selectStudyLanguage("de"))

            assertEquals(listOf("de" to "es"), models.downloads)
        }

    @Test
    fun `si no se puede pedir la descarga el idioma queda elegido y se informa`() =
        runTest {
            val error = IllegalStateException()
            models.onDownload = { throw error }

            assertEquals(SelectLanguageResult.Selected(downloadMegabytes = null), selectStudyLanguage("de"))

            assertEquals("de", languages.active.value["guest"])
            assertEquals(listOf<Throwable>(error), reporter.reported)
        }

    @Test
    fun `si falla es Unexpected y se informa`() =
        runTest {
            val error = IllegalStateException()
            languages.onSelect = { throw error }

            assertEquals(SelectLanguageResult.Unexpected, selectStudyLanguage("de"))
            assertEquals(listOf<Throwable>(error), reporter.reported)
            assertEquals(emptyList<Pair<String, String>>(), models.downloads)
        }

    @Test
    fun `sin sesion es Unexpected y no se guarda nada`() =
        runTest {
            accounts.session.value = null

            assertEquals(SelectLanguageResult.Unexpected, selectStudyLanguage("de"))
            assertEquals(emptyList<Selection>(), languages.selections)
            assertEquals(1, reporter.reported.size)
        }

    @Test
    fun `D7 cancelar no informa de ningun error`() {
        languages.onSelect = { throw CancellationException() }

        assertThrows(CancellationException::class.java) { runTest { selectStudyLanguage("de") } }
        assertEquals(emptyList<Throwable>(), reporter.reported)
    }
}
