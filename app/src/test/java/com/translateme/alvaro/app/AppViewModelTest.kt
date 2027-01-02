package com.translateme.alvaro.app

import com.translateme.alvaro.MainDispatcherRule
import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.account.EmptyAccount
import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.account.ObserveAppState
import com.translateme.alvaro.domain.account.Session
import com.translateme.alvaro.domain.account.SignInResult
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.language.DownloadMissingModels
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import com.translateme.alvaro.domain.language.FakeModelRepository
import com.translateme.alvaro.domain.sync.FakeUploadScheduler
import com.translateme.alvaro.domain.vocabulary.ConfirmDeletions
import com.translateme.alvaro.domain.vocabulary.FakeVocabularyRepository
import com.translateme.alvaro.domain.vocabulary.newWord
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val repository = FakeAccountRepository()
    private val languages = FakeLanguageRepository().apply { active.value = mapOf(repository.googleSession.userId to "de") }
    private val vocabulary = FakeVocabularyRepository()
    private val models = FakeModelRepository(downloaded = setOf("en", "de", "es"))
    private val emptyAccount = EmptyAccount()
    private val reporter = FakeErrorReporter()
    private var device = "es-ES"

    @Test
    fun `mientras no se conoce la sesion esta cargando`() {
        assertEquals(AppUiState.Loading, viewModel().uiState.value)
    }

    @Test
    fun `sin sesion se ve el login`() =
        runTest {
            assertEquals(AppUiState.SignedOut, collected(viewModel()).uiState.value)
        }

    @Test
    fun `con sesion e idioma activo se ven las cuatro secciones`() =
        runTest {
            repository.session.value = repository.googleSession

            assertEquals(AppUiState.Ready, collected(viewModel()).uiState.value)
        }

    @Test
    fun `sin idioma activo se pide elegirlo, y al elegirlo se ven las cuatro secciones`() =
        runTest {
            repository.session.value = repository.guestSession
            val viewModel = collected(viewModel())
            assertEquals(AppUiState.NeedsLanguage, viewModel.uiState.value)

            languages.active.value = mapOf(repository.guestSession.userId to "de")
            assertEquals(AppUiState.Ready, viewModel.uiState.value)
        }

    @Test
    fun `una cuenta de Google sin idioma guardado se prepara, y pasa a elegirlo si no tiene ninguno`() =
        runTest {
            languages.active.value = emptyMap()
            repository.session.value = repository.googleSession
            val viewModel = collected(viewModel())
            assertEquals(AppUiState.PreparingAccount, viewModel.uiState.value)

            emptyAccount.set(repository.googleSession.userId)
            assertEquals(AppUiState.NeedsLanguage, viewModel.uiState.value)
        }

    @Test
    fun `al entrar y al salir cambia lo que se ve`() =
        runTest {
            val viewModel = collected(viewModel())

            repository.session.value = repository.googleSession
            assertEquals(AppUiState.Ready, viewModel.uiState.value)

            repository.session.value = null
            assertEquals(AppUiState.SignedOut, viewModel.uiState.value)
        }

    @Test
    fun `si falla la lectura de la sesion se informa y se conserva lo que se veia`() =
        runTest {
            val failing = FailingRepository(repository.googleSession)
            val viewModel = collected(viewModel(failing))
            assertEquals(AppUiState.Ready, viewModel.uiState.value)
            assertEquals(0, reporter.reported.size)

            failing.failure.complete(Unit)

            assertEquals(AppUiState.Ready, viewModel.uiState.value)
            assertEquals(1, reporter.reported.size)
        }

    @Test
    fun `si falla la primera lectura se ve el login, y no la splash para siempre`() =
        runTest {
            assertEquals(AppUiState.SignedOut, collected(viewModel(FailingRepository())).uiState.value)
            assertEquals(1, reporter.reported.size)
        }

    @Test
    fun `al salir de Vocabulario los borrados pendientes son definitivos`() =
        runTest {
            repository.session.value = repository.guestSession
            vocabulary.addWord("guest", newWord("1", "de", "Umweg", "rodeo", null, Locale.forLanguageTag("es"), Instant.EPOCH))
            vocabulary.markForDeletion("guest", "1", Instant.EPOCH)
            assertEquals(1, vocabulary.observePendingDeletionCount("guest").first())

            viewModel().onVocabularyLeft()

            assertEquals(0, vocabulary.observePendingDeletionCount("guest").first())
            assertNull(vocabulary.getWord("guest", "1"))
        }

    @Test
    fun `al abrir la app con otro idioma en el dispositivo se descarga el nuevo par y las palabras no cambian`() =
        runTest {
            repository.session.value = repository.googleSession
            val word = newWord("1", "de", "Umweg", "rodeo", null, Locale.forLanguageTag("es"), Instant.EPOCH)
            vocabulary.addWord("google", word)
            val viewModel = viewModel()
            viewModel.onAppOpened()
            assertEquals(emptyList<Pair<String, String>>(), models.downloads)

            device = "fr-FR"
            viewModel.onAppOpened()

            assertEquals(listOf("de" to "fr"), models.downloads)
            assertEquals(word, vocabulary.getWord("google", "1"))
        }

    private fun viewModel(accountRepository: AccountRepository = repository) =
        AppViewModel(
            ObserveAppState(accountRepository, languages, vocabulary, FakeUploadScheduler(), emptyAccount, Clock.systemUTC(), reporter),
            ConfirmDeletions(accountRepository, vocabulary, Clock.systemUTC(), reporter),
            DownloadMissingModels(accountRepository, languages, models, { Locale.forLanguageTag(device) }, reporter),
            CoroutineScope(UnconfinedTestDispatcher()),
        )

    private fun TestScope.collected(viewModel: AppViewModel): AppViewModel {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return viewModel
    }
}

/** Emite [sessions] y falla al completar [failure], o enseguida si no hay ninguna. */
private class FailingRepository(
    private vararg val sessions: Session,
) : AccountRepository {
    val failure = CompletableDeferred<Unit>()

    override fun observeSession(): Flow<Session?> =
        flow {
            sessions.forEach { emit(it) }
            if (sessions.isNotEmpty()) failure.await()
            throw IllegalStateException()
        }

    override suspend fun signInWithGoogle(idToken: String): SignInResult = error("No se usa")

    override suspend fun signInAsGuest(): SignInResult = error("No se usa")
}
