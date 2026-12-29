package com.translateme.alvaro.feature.login

import com.translateme.alvaro.MainDispatcherRule
import com.translateme.alvaro.domain.account.CheckConnection
import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.account.SignInAsGuest
import com.translateme.alvaro.domain.account.SignInResult
import com.translateme.alvaro.domain.account.SignInWithGoogle
import com.translateme.alvaro.domain.common.FakeConnectivity
import com.translateme.alvaro.domain.common.FakeErrorReporter
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class LoginViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val repository = FakeAccountRepository()
    private val connectivity = FakeConnectivity()
    private val reporter = FakeErrorReporter()
    private val viewModel =
        LoginViewModel(
            CheckConnection(connectivity),
            SignInWithGoogle(repository, reporter),
            SignInAsGuest(repository, reporter),
            reporter,
        )

    private val state get() = viewModel.uiState.value

    @Test
    fun `tocar Google con conexion pide abrir la hoja de cuentas una vez`() {
        viewModel.onEvent(LoginEvent.GoogleClicked)
        assertEquals(LoginUiState(launchGoogleRequest = true), state)

        viewModel.onEvent(LoginEvent.GoogleRequestLaunched)
        assertEquals(LoginUiState(), state)
    }

    @Test
    fun `sin conexion los dos botones avisan y no hacen nada mas`() {
        connectivity.connected = false

        listOf(LoginEvent.GoogleClicked, LoginEvent.GuestClicked).forEach { click ->
            viewModel.onEvent(click)
            assertEquals(LoginUiState(message = LoginMessage.NO_CONNECTION), state)

            viewModel.onEvent(LoginEvent.MessageConsumed)
            assertEquals(LoginUiState(), state)
        }
    }

    @Test
    fun `al elegir una cuenta carga hasta que se inicia la sesion`() {
        val answer = CompletableDeferred<SignInResult>()
        repository.signIn = answer::await

        viewModel.onEvent(LoginEvent.GoogleCredentialReceived("token"))
        assertEquals(LoginUiState(isLoading = true), state)
        assertEquals(listOf("token"), repository.receivedTokens)

        // Sigue cargando: la raíz sustituye el login al cambiar la sesión, y así no se ven los botones entretanto.
        answer.complete(SignInResult.SignedIn)
        assertEquals(LoginUiState(isLoading = true), state)
    }

    @Test
    fun `al tocar invitado carga hasta que se inicia la sesion, sin pedir otro usuario`() {
        val answer = CompletableDeferred<SignInResult>()
        var attempts = 0
        repository.guestSignIn = {
            attempts++
            answer.await()
        }

        repeat(2) { viewModel.onEvent(LoginEvent.GuestClicked) }
        assertEquals(LoginUiState(isLoading = true), state)
        assertEquals(1, attempts)

        answer.complete(SignInResult.SignedIn)
        assertEquals(LoginUiState(isLoading = true), state)
    }

    @Test
    fun `si falla la entrada como invitado vuelve al login con el aviso, y se puede reintentar`() {
        repository.guestSignIn = { throw IllegalStateException() }
        viewModel.onEvent(LoginEvent.GuestClicked)
        assertEquals(LoginUiState(message = LoginMessage.AUTH_FAILED), state)

        repository.guestSignIn = { SignInResult.NoConnection }
        viewModel.onEvent(LoginEvent.GuestClicked)
        assertEquals(LoginUiState(message = LoginMessage.NO_CONNECTION), state)
    }

    @Test
    fun `A3 cancelar la hoja de cuentas vuelve al login sin mensaje`() {
        viewModel.onEvent(LoginEvent.GoogleClicked)
        viewModel.onEvent(LoginEvent.GoogleRequestLaunched)

        viewModel.onEvent(LoginEvent.GoogleRequestCancelled)

        assertEquals(LoginUiState(), state)
        assertEquals(emptyList<Throwable>(), reporter.reported)
    }

    @Test
    fun `sin cuentas de Google en el dispositivo avisa`() {
        viewModel.onEvent(LoginEvent.NoGoogleAccountFound)

        assertEquals(LoginUiState(message = LoginMessage.NO_GOOGLE_ACCOUNT), state)
    }

    @Test
    fun `si falla la autenticacion vuelve al login con el aviso`() {
        repository.signIn = { throw IllegalStateException() }

        viewModel.onEvent(LoginEvent.GoogleCredentialReceived("token"))

        assertEquals(LoginUiState(message = LoginMessage.AUTH_FAILED), state)
    }

    @Test
    fun `si la red cae al autenticar avisa de que falta conexion`() {
        repository.signIn = { SignInResult.NoConnection }

        viewModel.onEvent(LoginEvent.GoogleCredentialReceived("token"))

        assertEquals(LoginUiState(message = LoginMessage.NO_CONNECTION), state)
    }

    @Test
    fun `si falla la hoja de cuentas avisa e informa del error`() {
        val error = IllegalStateException()

        viewModel.onEvent(LoginEvent.GoogleRequestFailed(error))

        assertEquals(LoginUiState(message = LoginMessage.AUTH_FAILED), state)
        assertEquals(listOf<Throwable>(error), reporter.reported)
    }

    @Test
    fun `volver a tocar Google quita el aviso anterior`() {
        viewModel.onEvent(LoginEvent.NoGoogleAccountFound)

        viewModel.onEvent(LoginEvent.GoogleClicked)

        assertEquals(LoginUiState(launchGoogleRequest = true), state)
    }
}
