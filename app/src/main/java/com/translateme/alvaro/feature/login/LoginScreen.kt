package com.translateme.alvaro.feature.login

import android.content.Context
import androidx.activity.compose.LocalActivity
import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.translateme.alvaro.R
import com.translateme.alvaro.ui.components.AppLayout
import com.translateme.alvaro.ui.components.AppSnackbarHost
import com.translateme.alvaro.ui.components.FullScreen
import com.translateme.alvaro.ui.components.FullScreenLoading
import com.translateme.alvaro.ui.components.LightSystemBarIcons
import com.translateme.alvaro.ui.components.LocalAppLayout
import com.translateme.alvaro.ui.components.PrimaryGameButton
import com.translateme.alvaro.ui.components.ProvideAppLayout
import com.translateme.alvaro.ui.components.ScreenPreviews
import com.translateme.alvaro.ui.components.SecondaryGameButton
import com.translateme.alvaro.ui.theme.AppTheme
import com.translateme.alvaro.ui.theme.LocalAppColors
import com.translateme.alvaro.ui.theme.LocalAppSpacing
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private val LogoSize = 160.dp
private val ButtonsMaxWidth = 360.dp
private val ContentMaxWidth = 600.dp

@Composable
fun LoginRoute(
    viewModel: LoginViewModel,
    requestGoogleAccount: suspend (Context) -> LoginEvent = ::requestGoogleAccount,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalActivity.current ?: LocalContext.current
    val scope = rememberCoroutineScope()
    var request by remember { mutableStateOf<Job?>(null) }
    LaunchedEffect(state.launchGoogleRequest) {
        if (state.launchGoogleRequest) {
            // La hoja tarda un poco en salir: un segundo toque no debe abrir otra.
            if (request?.isActive != true) {
                request = scope.launch { viewModel.onEvent(requestGoogleAccount(context)) }
            }
            viewModel.onEvent(LoginEvent.GoogleRequestLaunched)
        }
    }
    LoginScreen(state, viewModel::onEvent)
}

@Composable
fun LoginScreen(
    state: LoginUiState,
    onEvent: (LoginEvent) -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val message = state.message?.let { stringResource(it.textRes) }
    LaunchedEffect(message) {
        if (message != null) {
            snackbarHostState.showSnackbar(message)
            onEvent(LoginEvent.MessageConsumed)
        }
    }
    if (!state.isLoading) LightSystemBarIcons()
    Scaffold(
        snackbarHost = { AppSnackbarHost(snackbarHostState) },
        containerColor = if (state.isLoading) MaterialTheme.colorScheme.surface else LocalAppColors.current.gameSurface,
    ) { padding ->
        val modifier = Modifier.padding(padding)
        if (state.isLoading) FullScreenLoading(modifier) else LoginContent(onEvent, modifier)
    }
}

@Composable
private fun LoginContent(
    onEvent: (LoginEvent) -> Unit,
    modifier: Modifier = Modifier,
) = FullScreen(modifier) {
    if (LocalAppLayout.current == AppLayout.SHORT) {
        Row(
            modifier = Modifier.widthIn(max = ContentMaxWidth),
            horizontalArrangement = Arrangement.spacedBy(LocalAppSpacing.current.xxl),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Brand(Modifier.weight(1f))
            LoginButtons(onEvent, Modifier.weight(1f))
        }
    } else {
        Brand()
        LoginButtons(onEvent, Modifier.widthIn(max = ButtonsMaxWidth))
    }
}

@Composable
private fun Brand(modifier: Modifier = Modifier) =
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, modifier = Modifier.size(LogoSize))
        Text(
            text = stringResource(R.string.app_name),
            color = LocalAppColors.current.onGameSurface,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.headlineMedium,
        )
    }

@Composable
private fun LoginButtons(
    onEvent: (LoginEvent) -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier, verticalArrangement = Arrangement.spacedBy(LocalAppSpacing.current.m)) {
    PrimaryGameButton(stringResource(R.string.login_google), { onEvent(LoginEvent.GoogleClicked) }, Modifier.fillMaxWidth())
    SecondaryGameButton(stringResource(R.string.login_guest), { onEvent(LoginEvent.GuestClicked) }, Modifier.fillMaxWidth())
}

@get:StringRes
private val LoginMessage.textRes: Int
    get() =
        when (this) {
            LoginMessage.NO_CONNECTION -> R.string.login_no_connection
            LoginMessage.NO_GOOGLE_ACCOUNT -> R.string.login_no_google_account
            LoginMessage.AUTH_FAILED -> R.string.login_auth_failed
        }

@ScreenPreviews
@Composable
private fun LoginScreenPreview() {
    AppTheme { ProvideAppLayout { LoginScreen(LoginUiState(), onEvent = {}) } }
}

@ScreenPreviews
@Composable
private fun LoadingLoginScreenPreview() {
    AppTheme { ProvideAppLayout { LoginScreen(LoginUiState(isLoading = true), onEvent = {}) } }
}
