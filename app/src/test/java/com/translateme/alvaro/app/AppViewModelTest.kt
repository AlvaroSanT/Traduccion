package com.translateme.alvaro.app

import com.translateme.alvaro.MainDispatcherRule
import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.account.ObserveAppState
import com.translateme.alvaro.domain.account.Session
import com.translateme.alvaro.domain.account.SignInResult
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val repository = FakeAccountRepository()
    private val languages = FakeLanguageRepository().apply { active.value = mapOf(repository.googleSession.userId to "de") }
    private val reporter = FakeErrorReporter()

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
            assertEquals(AppUiState.Ready, collected(viewModel(FailingRepository(repository.googleSession))).uiState.value)
            assertEquals(1, reporter.reported.size)
        }

    @Test
    fun `si falla la primera lectura se ve el login, y no la splash para siempre`() =
        runTest {
            assertEquals(AppUiState.SignedOut, collected(viewModel(FailingRepository())).uiState.value)
            assertEquals(1, reporter.reported.size)
        }

    private fun viewModel(accountRepository: AccountRepository = repository) =
        AppViewModel(ObserveAppState(accountRepository, languages, reporter))

    private fun TestScope.collected(viewModel: AppViewModel): AppViewModel {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return viewModel
    }
}

/** Emite [sessions] y después falla. */
private class FailingRepository(
    private vararg val sessions: Session,
) : AccountRepository {
    override fun observeSession(): Flow<Session?> =
        flow {
            sessions.forEach { emit(it) }
            throw IllegalStateException()
        }

    override suspend fun signInWithGoogle(idToken: String): SignInResult = error("No se usa")

    override suspend fun signInAsGuest(): SignInResult = error("No se usa")
}
