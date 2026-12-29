package com.translateme.alvaro.feature.home

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.translateme.alvaro.R
import com.translateme.alvaro.ui.components.AppSnackbarHost
import com.translateme.alvaro.ui.components.EmptyState
import com.translateme.alvaro.ui.components.FullScreen
import com.translateme.alvaro.ui.components.ScreenPreviews
import com.translateme.alvaro.ui.theme.AppTheme

@Composable
fun HomeRoute(
    viewModel: HomeViewModel,
    snackbarHostState: SnackbarHostState,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    HomeScreen(state, snackbarHostState)
}

/** Provisional: [state] no lleva nada hasta que haya contenido. */
@Composable
fun HomeScreen(
    state: HomeUiState,
    snackbarHostState: SnackbarHostState,
) {
    val name = stringResource(R.string.destination_home)
    Scaffold(
        modifier = Modifier.semantics { paneTitle = name },
        snackbarHost = { AppSnackbarHost(snackbarHostState) },
    ) { padding ->
        FullScreen(Modifier.padding(padding)) {
            EmptyState(R.drawable.ic_home, stringResource(R.string.home_empty))
        }
    }
}

@ScreenPreviews
@Composable
private fun HomeScreenPreview() {
    AppTheme { HomeScreen(HomeUiState, remember { SnackbarHostState() }) }
}
