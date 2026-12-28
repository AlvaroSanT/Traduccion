package com.translateme.alvaro.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable

/** El de cada pantalla, en su `Scaffold`: así el FAB se aparta. */
@Composable
fun AppSnackbarHost(state: SnackbarHostState) =
    SnackbarHost(state) { data ->
        Snackbar(data, shape = MaterialTheme.shapes.small)
    }
