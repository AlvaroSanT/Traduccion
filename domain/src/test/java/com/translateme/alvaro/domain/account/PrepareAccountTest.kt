package com.translateme.alvaro.domain.account

import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PrepareAccountTest {
    private val accounts = FakeAccountRepository().apply { session.value = googleSession }
    private val languages = FakeLanguageRepository()
    private val downloader = FakeAccountDownloader()
    private val emptyAccount = EmptyAccount()
    private val reporter = FakeErrorReporter()
    private var downloadsStarted = 0
    private val prepareAccount = PrepareAccount(accounts, languages, downloader, emptyAccount, reporter)

    @Test
    fun `una cuenta sin idiomas pasa a elegir el primero`() =
        runTest {
            assertEquals(PrepareAccountResult.NoLanguages, prepare())

            assertEquals("google", emptyAccount.userId.value)
            assertEquals(0, downloadsStarted)
            assertNull(activeLanguage())
        }

    @Test
    fun `el activo es el ultimo elegido, desde que su vocabulario esta bajado, y los demas se piden`() =
        runTest {
            downloader.languages = listOf("fr", "de")
            downloader.onDownload = {
                assertEquals(1, downloadsStarted)
                assertNull(activeLanguage())
                true
            }

            assertEquals(PrepareAccountResult.Ready, prepare())

            assertEquals(listOf("fr"), downloader.downloads)
            assertEquals("fr", activeLanguage())
            assertEquals(listOf("google"), downloader.scheduled)
            // No es una elección del usuario: no cambia cuándo lo eligió.
            assertEquals(0, languages.selections.size)
            assertNull(emptyAccount.userId.value)
        }

    @Test
    fun `M12 A2 sin respuesta a la consulta falla, y no se toma por una cuenta sin idiomas`() =
        runTest {
            downloader.languages = null

            assertEquals(PrepareAccountResult.Failed, prepare())

            assertNull(emptyAccount.userId.value)
            assertNull(activeLanguage())
            assertEquals(emptyList<Throwable>(), reporter.reported)
        }

    @Test
    fun `si la descarga no termina no hay idioma activo, y al repetir se completa`() =
        runTest {
            downloader.languages = listOf("de")
            downloader.onDownload = { false }
            assertEquals(PrepareAccountResult.Failed, prepare())
            assertNull(activeLanguage())

            downloader.onDownload = { true }
            assertEquals(PrepareAccountResult.Ready, prepare())
            assertEquals("de", activeLanguage())
        }

    @Test
    fun `un error inesperado se informa y se puede repetir`() =
        runTest {
            downloader.onCheck = { throw IllegalStateException() }

            assertEquals(PrepareAccountResult.Failed, prepare())

            assertEquals(1, reporter.reported.size)
        }

    @Test
    fun `M13 de un invitado no se consulta nada`() =
        runTest {
            accounts.session.value = accounts.guestSession

            assertEquals(PrepareAccountResult.Failed, prepare())

            assertEquals(0, downloader.checks)
        }

    private suspend fun prepare() = prepareAccount(onDownloadStarted = { downloadsStarted++ })

    private suspend fun activeLanguage() = languages.observeActiveLanguage("google").first()
}
