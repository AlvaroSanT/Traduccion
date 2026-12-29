package com.translateme.alvaro.domain.account

import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import com.translateme.alvaro.domain.language.LanguageRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class ObserveAppStateTest {
    private val accounts = FakeAccountRepository()
    private val languages = FakeLanguageRepository()
    private val reporter = FakeErrorReporter()

    @Test
    fun `sin idioma activo hay que elegirlo, y al elegirlo o salir cambia el estado`() =
        runTest {
            val states = mutableListOf<AppState>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                ObserveAppState(accounts, languages, reporter)().toList(states)
            }

            accounts.session.value = accounts.guestSession
            languages.selectLanguage("guest", "de", Instant.EPOCH)
            // Cambiar de idioma no cambia el estado.
            languages.selectLanguage("guest", "fr", Instant.EPOCH)
            accounts.session.value = null

            assertEquals(listOf(AppState.SignedOut, AppState.NeedsLanguage, AppState.Ready, AppState.SignedOut), states)
        }

    @Test
    fun `una cuenta de Google sin idioma activo tambien tiene que elegirlo`() =
        runTest {
            val states = mutableListOf<AppState>()
            languages.selectLanguage("guest", "de", Instant.EPOCH)
            accounts.session.value = accounts.googleSession
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                ObserveAppState(accounts, languages, reporter)().toList(states)
            }

            assertEquals(listOf<AppState>(AppState.NeedsLanguage), states)
        }

    @Test
    fun `si falla se informa y el error llega a quien observa`() =
        runTest {
            accounts.session.value = accounts.guestSession
            val failing =
                object : LanguageRepository by languages {
                    override fun observeActiveLanguage(userId: String): Flow<String?> = flow { throw IllegalStateException() }
                }

            val failure = runCatching { ObserveAppState(accounts, failing, reporter)().toList() }.exceptionOrNull()

            // No es la misma instancia: al pasar de una corrutina a otra, se copia para completar la traza.
            assertTrue(failure is IllegalStateException)
            assertTrue(reporter.reported.single() is IllegalStateException)
        }
}
