package com.translateme.alvaro.domain.account

import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import com.translateme.alvaro.domain.language.LanguageRepository
import com.translateme.alvaro.domain.sync.FakeUploadScheduler
import com.translateme.alvaro.domain.sync.UploadScheduler
import com.translateme.alvaro.domain.vocabulary.FakeVocabularyRepository
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import com.translateme.alvaro.domain.vocabulary.newWord
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class ObserveAppStateTest {
    private val accounts = FakeAccountRepository()
    private val languages = FakeLanguageRepository()
    private val vocabulary = FakeVocabularyRepository()
    private val uploads = FakeUploadScheduler()
    private val emptyAccount = EmptyAccount()
    private val reporter = FakeErrorReporter()

    @Test
    fun `sin idioma activo hay que elegirlo, y al elegirlo o salir cambia el estado`() =
        runTest {
            val states = mutableListOf<AppState>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                observeAppState()().toList(states)
            }

            accounts.session.value = accounts.guestSession
            languages.selectLanguage("guest", "de", Instant.EPOCH)
            // Cambiar de idioma no cambia el estado.
            languages.selectLanguage("guest", "fr", Instant.EPOCH)
            accounts.session.value = null

            assertEquals(listOf(AppState.SignedOut, AppState.NeedsLanguage, AppState.Ready, AppState.SignedOut), states)
        }

    @Test
    fun `una cuenta de Google sin idioma activo se prepara, y solo lo elige si se sabe que no tiene ninguno`() =
        runTest {
            val states = mutableListOf<AppState>()
            languages.selectLanguage("guest", "de", Instant.EPOCH)
            accounts.session.value = accounts.googleSession
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                observeAppState()().toList(states)
            }
            assertEquals(listOf<AppState>(AppState.PreparingAccount), states)

            emptyAccount.set("google")
            languages.selectLanguage("google", "de", Instant.EPOCH)

            assertEquals(listOf(AppState.PreparingAccount, AppState.NeedsLanguage, AppState.Ready), states)
        }

    @Test
    fun `al salir y volver a entrar, una cuenta sin idiomas se prepara otra vez`() =
        runTest {
            val states = mutableListOf<AppState>()
            accounts.session.value = accounts.googleSession
            emptyAccount.set("google")
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
                observeAppState()().toList(states)
            }

            accounts.session.value = null
            accounts.session.value = accounts.googleSession

            assertEquals(listOf(AppState.NeedsLanguage, AppState.SignedOut, AppState.PreparingAccount), states)
        }

    @Test
    fun `si falla se informa y el error llega a quien observa`() =
        runTest {
            accounts.session.value = accounts.guestSession
            val failing =
                object : LanguageRepository by languages {
                    override fun observeActiveLanguage(userId: String): Flow<String?> = flow { throw IllegalStateException() }
                }

            val failure = runCatching { observeAppState(languages = failing)().toList() }.exceptionOrNull()

            // No es la misma instancia: al pasar de una corrutina a otra, se copia para completar la traza.
            assertTrue(failure is IllegalStateException)
            assertTrue(reporter.reported.single() is IllegalStateException)
        }

    @Test
    fun `M11 al arrancar, los borrados pendientes son definitivos antes de conocerse el estado`() =
        runTest {
            givenPendingDeletion("1")

            assertEquals(AppState.Ready, observeAppState()().first())

            assertEquals(0, vocabulary.observePendingDeletionCount("guest").first())
            vocabulary.undoDeletions("guest")
            assertNull(vocabulary.getWord("guest", "1"))
        }

    @Test
    fun `volver a la app sin que haya muerto no hace definitivo lo que aun se puede deshacer`() =
        runTest {
            val observeAppState = observeAppState()
            givenPendingDeletion("1")
            observeAppState().first()
            givenPendingDeletion("2")

            observeAppState().first()

            assertEquals(1, vocabulary.observePendingDeletionCount("guest").first())
        }

    @Test
    fun `si no se pueden completar los borrados se informa y la app se abre igual`() =
        runTest {
            givenPendingDeletion("1")
            val failing =
                object : VocabularyRepository by vocabulary {
                    override suspend fun confirmDeletions(
                        userId: String,
                        now: Instant,
                    ): Unit = throw IllegalStateException()
                }

            assertEquals(AppState.Ready, observeAppState(vocabulary = failing)().first())
            assertEquals(1, reporter.reported.size)
        }

    @Test
    fun `cada vez que se abre la app se reintenta subir lo pendiente`() =
        runTest {
            accounts.session.value = accounts.googleSession
            val observeAppState = observeAppState()

            observeAppState().first()
            observeAppState().first()

            assertEquals(List(2) { accounts.googleSession.userId }, uploads.scheduled)
        }

    @Test
    fun `si no se puede pedir la subida se informa y la app se abre igual`() =
        runTest {
            accounts.session.value = accounts.googleSession

            val state = observeAppState(uploads = { throw IllegalStateException() })().first()

            assertEquals(AppState.PreparingAccount, state)
            assertEquals(1, reporter.reported.size)
        }

    private suspend fun givenPendingDeletion(id: String) {
        accounts.session.value = accounts.guestSession
        languages.selectLanguage("guest", "de", Instant.EPOCH)
        vocabulary.addWord("guest", newWord(id, "de", "Umweg", "rodeo", null, Locale.forLanguageTag("es"), Instant.EPOCH))
        vocabulary.markForDeletion("guest", id, Instant.EPOCH)
    }

    private fun observeAppState(
        languages: LanguageRepository = this.languages,
        vocabulary: VocabularyRepository = this.vocabulary,
        uploads: UploadScheduler = this.uploads,
    ) = ObserveAppState(accounts, languages, vocabulary, uploads, emptyAccount, Clock.systemUTC(), reporter)
}
