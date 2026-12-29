package com.translateme.alvaro.feature.profile

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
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
fun ProfileRoute(
    viewModel: ProfileViewModel,
    onSettingsClick: () -> Unit,
    snackbarHostState: SnackbarHostState,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ProfileScreen(state, onSettingsClick, snackbarHostState)
}

/** Provisional: [state] no lleva nada hasta que haya contenido. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    state: ProfileUiState,
    onSettingsClick: () -> Unit,
    snackbarHostState: SnackbarHostState,
) {
    val name = stringResource(R.string.destination_profile)
    Scaffold(
        modifier = Modifier.semantics { paneTitle = name },
        topBar = { ProfileTopBar(onSettingsClick) },
        snackbarHost = { AppSnackbarHost(snackbarHostState) },
    ) { padding ->
        FullScreen(Modifier.padding(padding)) {
            // Deja debajo el mismo hueco que ocupa la barra: así queda a la misma altura que en Inicio.
            EmptyState(
                icon = R.drawable.ic_person,
                text = stringResource(R.string.profile_empty),
                modifier = Modifier.padding(bottom = TopAppBarDefaults.TopAppBarExpandedHeight),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileTopBar(onSettingsClick: () -> Unit) =
    TopAppBar(
        title = {},
        actions = {
            IconButton(onClick = onSettingsClick) {
                Icon(painterResource(R.drawable.ic_settings), contentDescription = stringResource(R.string.settings))
            }
        },
    )

@ScreenPreviews
@Composable
private fun ProfileScreenPreview() {
    AppTheme { ProfileScreen(ProfileUiState, onSettingsClick = {}, remember { SnackbarHostState() }) }
}
