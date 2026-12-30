package com.translateme.alvaro.feature.game

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable

@Composable
fun GameRoute(
    viewModel: GameViewModel,
    onAborted: (AbortReason) -> Unit,
    onFinished: (saveFailed: Boolean) -> Unit,
    snackbarHostState: SnackbarHostState,
) = Unit

@Composable
fun GameScreen(
    state: GameUiState,
    onEvent: (GameEvent) -> Unit,
    snackbarHostState: SnackbarHostState,
) = Unit
