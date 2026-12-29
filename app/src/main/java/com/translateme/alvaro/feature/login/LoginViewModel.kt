package com.translateme.alvaro.feature.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.translateme.alvaro.domain.account.CheckConnection
import com.translateme.alvaro.domain.account.SignInAsGuest
import com.translateme.alvaro.domain.account.SignInResult
import com.translateme.alvaro.domain.account.SignInWithGoogle
import com.translateme.alvaro.domain.common.ErrorReporter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LoginUiState(
    val isLoading: Boolean = false,
    /** La UI tiene que abrir la hoja de cuentas de Google: necesita la Activity. */
    val launchGoogleRequest: Boolean = false,
    val message: LoginMessage? = null,
)

enum class LoginMessage { NO_CONNECTION, NO_GOOGLE_ACCOUNT, AUTH_FAILED }

sealed interface LoginEvent {
    data object GoogleClicked : LoginEvent

    data object GuestClicked : LoginEvent

    data object GoogleRequestLaunched : LoginEvent

    data class GoogleCredentialReceived(
        val idToken: String,
    ) : LoginEvent

    data object GoogleRequestCancelled : LoginEvent

    data object NoGoogleAccountFound : LoginEvent

    data class GoogleRequestFailed(
        val error: Exception,
    ) : LoginEvent

    data object MessageConsumed : LoginEvent
}

@HiltViewModel
class LoginViewModel
    @Inject
    constructor(
        private val checkConnection: CheckConnection,
        private val signInWithGoogle: SignInWithGoogle,
        private val signInAsGuest: SignInAsGuest,
        private val errorReporter: ErrorReporter,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow(LoginUiState())
        val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

        fun onEvent(event: LoginEvent) {
            when (event) {
                LoginEvent.GoogleClicked -> {
                    ifConnected { _uiState.update { it.copy(launchGoogleRequest = true, message = null) } }
                }

                LoginEvent.GuestClicked -> {
                    ifConnected { signIn { signInAsGuest() } }
                }

                LoginEvent.GoogleRequestLaunched -> {
                    _uiState.update { it.copy(launchGoogleRequest = false) }
                }

                is LoginEvent.GoogleCredentialReceived -> {
                    signIn { signInWithGoogle(event.idToken) }
                }

                LoginEvent.GoogleRequestCancelled -> {}

                LoginEvent.NoGoogleAccountFound -> {
                    show(LoginMessage.NO_GOOGLE_ACCOUNT)
                }

                is LoginEvent.GoogleRequestFailed -> {
                    errorReporter.report(event.error)
                    show(LoginMessage.AUTH_FAILED)
                }

                LoginEvent.MessageConsumed -> {
                    _uiState.update { it.copy(message = null) }
                }
            }
        }

        private fun ifConnected(action: () -> Unit) = if (checkConnection()) action() else show(LoginMessage.NO_CONNECTION)

        private fun signIn(authenticate: suspend () -> SignInResult) {
            // Un segundo toque antes de que se oculten los botones no debe crear otro usuario.
            if (_uiState.value.isLoading) return
            _uiState.update { it.copy(isLoading = true, message = null) }
            viewModelScope.launch {
                when (authenticate()) {
                    // Sigue cargando: al cambiar la sesión, la raíz sustituye el login.
                    SignInResult.SignedIn -> Unit

                    SignInResult.NoConnection -> show(LoginMessage.NO_CONNECTION)

                    SignInResult.AuthFailed -> show(LoginMessage.AUTH_FAILED)
                }
            }
        }

        private fun show(message: LoginMessage) = _uiState.update { it.copy(isLoading = false, message = message) }
    }
