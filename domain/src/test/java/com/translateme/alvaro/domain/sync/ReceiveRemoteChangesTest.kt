package com.translateme.alvaro.domain.sync

import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import com.translateme.alvaro.domain.language.LanguageRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ReceiveRemoteChangesTest {
    private val accounts = FakeAccountRepository()
    private val languages = FakeLanguageRepository()
    private val receiver = FakeChangesReceiver()
    private val reporter = FakeErrorReporter()

    @Test
    fun `M13 de un invitado no se escucha nada`() =
        runTest {
            accounts.session.value = accounts.guestSession
            languages.selectLanguage("guest", "de", Instant.EPOCH)

            start()

            assertEquals(emptyList<String>(), receiver.received)
        }

    @Test
    fun `con una cuenta de Google se escucha desde que hay idioma activo, y cambiar de idioma no lo reinicia`() =
        runTest {
            accounts.session.value = accounts.googleSession
            start()
            assertEquals(emptyList<String>(), receiver.received)

            languages.selectLanguage("google", "de", Instant.EPOCH)
            languages.selectLanguage("google", "fr", Instant.EPOCH)

            assertEquals("google", receiver.current)
            assertEquals(listOf("google"), receiver.received)
        }

    @Test
    fun `al salir de la cuenta se deja de escuchar`() =
        runTest {
            accounts.session.value = accounts.googleSession
            languages.selectLanguage("google", "de", Instant.EPOCH)
            start()
            assertEquals("google", receiver.current)

            accounts.session.value = null

            assertNull(receiver.current)
        }

    @Test
    fun `si falla la lectura de la sesion se informa y la app sigue`() =
        runTest {
            accounts.session.value = accounts.googleSession
            val failing =
                object : LanguageRepository by languages {
                    override fun observeActiveLanguage(userId: String): Flow<String?> = flow { throw IllegalStateException() }
                }

            ReceiveRemoteChanges(accounts, failing, receiver, reporter)()

            assertEquals(1, reporter.reported.size)
        }

    private fun TestScope.start() {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            ReceiveRemoteChanges(accounts, languages, receiver, reporter)()
        }
    }
}
