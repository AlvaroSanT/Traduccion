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
            val error = IllegalStateException()
            val failing =
                object : AccountRepository {
                    override fun observeSession(): Flow<Session?> =
                        flow {
                            emit(repository.googleSession)
                            throw error
                        }

                    override suspend fun signInWithGoogle(idToken: String): SignInResult = error("No se usa")
                }

            assertEquals(AppUiState.Ready, collected(viewModel(failing)).uiState.value)
            assertEquals(listOf<Throwable>(error), reporter.reported)
        }

    private fun viewModel(accountRepository: AccountRepository = repository) = AppViewModel(ObserveSession(accountRepository, reporter))

    private fun TestScope.collected(viewModel: AppViewModel): AppViewModel {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return viewModel
    }
}
