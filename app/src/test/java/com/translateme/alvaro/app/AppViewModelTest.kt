package com.translateme.alvaro.app

import com.translateme.alvaro.MainDispatcherRule
import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.account.ObserveSession
import com.translateme.alvaro.domain.account.Session
import com.translateme.alvaro.domain.account.SignInResult
import com.translateme.alvaro.domain.common.FakeErrorReporter
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val repository = FakeAccountRepository()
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
    fun `con sesion se ven las cuatro secciones`() =
        runTest {
            repository.session.value = repository.googleSession

            assertEquals(AppUiState.Ready, collected(viewModel()).uiState.value)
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

    @Test
    fun `despues de un fallo se vuelve a leer la sesion, y entrar abre las cuatro secciones`() =
        runTest {
            var failures = 1
            val recovering =
                object : AccountRepository by repository {
                    override fun observeSession(): Flow<Session?> =
                        flow {
                            if (failures-- > 0) throw IllegalStateException()
                            emitAll(repository.observeSession())
                        }
                }
            val viewModel = collected(viewModel(recovering))
            assertEquals(AppUiState.SignedOut, viewModel.uiState.value)

            repository.session.value = repository.googleSession
            advanceTimeBy(1.minutes)

            assertEquals(AppUiState.Ready, viewModel.uiState.value)
            assertEquals(1, reporter.reported.size)
        }

    @Test
    fun `si el fallo es permanente, los reintentos se espacian`() =
        runTest {
            collected(viewModel(FailingRepository()))

            advanceTimeBy(1.hours)

            assertTrue("Informes: ${reporter.reported.size}", reporter.reported.size in 2..50)
        }

    private fun viewModel(accountRepository: AccountRepository = repository) = AppViewModel(ObserveSession(accountRepository, reporter))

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
}
