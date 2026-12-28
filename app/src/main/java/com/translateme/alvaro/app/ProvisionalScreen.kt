package com.translateme.alvaro.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import com.translateme.alvaro.ui.components.AppSnackbarHost
import com.translateme.alvaro.ui.components.labelRes
import com.translateme.alvaro.ui.navigation.TopLevelKey

/** Ocupa el sitio de cada destino hasta que llega su pantalla. */
@Composable
fun ProvisionalScreen(
    destination: TopLevelKey,
    snackbarHostState: SnackbarHostState,
) {
    val name = stringResource(destination.labelRes)
    Scaffold(
        modifier = Modifier.semantics { paneTitle = name },
        snackbarHost = { AppSnackbarHost(snackbarHostState) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            Text(name)
        }
    }
}
