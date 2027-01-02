package com.translateme.alvaro.feature.login

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.translateme.alvaro.R
import com.translateme.alvaro.ui.components.FullScreenError
import com.translateme.alvaro.ui.components.FullScreenLoading
import com.translateme.alvaro.ui.components.ProvideAppLayout
import com.translateme.alvaro.ui.components.ScreenPreviews
import com.translateme.alvaro.ui.theme.AppTheme

@Composable
fun PreparingAccountRoute(viewModel: PreparingAccountViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    PreparingAccountScreen(state, viewModel::onEvent)
}

@Composable
fun PreparingAccountScreen(
    state: PreparingAccountUiState,
    onEvent: (PreparingAccountEvent) -> Unit,
) = Scaffold(containerColor = MaterialTheme.colorScheme.surface) { padding ->
    val modifier = Modifier.padding(padding)
    if (state !is PreparingAccountUiState) when (state) {
        // Igual que la carga del login: se percibe una sola espera.
        PreparingAccountUiState.CheckingLanguages -> {
            FullScreenLoading(modifier)
        }

        PreparingAccountUiState.DownloadingVocabulary -> {
            FullScreenLoading(modifier, stringResource(R.string.preparing_account))
        }

        PreparingAccountUiState.Error -> {
            FullScreenError(
                message = stringResource(R.string.preparing_account_failed),
                onRetryClick = { onEvent(PreparingAccountEvent.RetryClicked) },
                modifier = modifier,
            )
        }
    }
}

@ScreenPreviews
@Composable
private fun CheckingPreparingAccountScreenPreview() {
    AppTheme { ProvideAppLayout { PreparingAccountScreen(PreparingAccountUiState.CheckingLanguages, onEvent = {}) } }
}

@ScreenPreviews
@Composable
private fun DownloadingPreparingAccountScreenPreview() {
    AppTheme { ProvideAppLayout { PreparingAccountScreen(PreparingAccountUiState.DownloadingVocabulary, onEvent = {}) } }
}

@ScreenPreviews
@Composable
private fun ErrorPreparingAccountScreenPreview() {
    AppTheme { ProvideAppLayout { PreparingAccountScreen(PreparingAccountUiState.Error, onEvent = {}) } }
}
