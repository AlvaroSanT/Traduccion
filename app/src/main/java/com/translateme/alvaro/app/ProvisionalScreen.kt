package com.translateme.alvaro.app

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import com.translateme.alvaro.R
import com.translateme.alvaro.ui.components.AppSnackbarHost
import com.translateme.alvaro.ui.components.ScreenPreviews
import com.translateme.alvaro.ui.theme.AppTheme

/** Ocupa el sitio de cada pantalla hasta que está hecha. */
@Composable
fun ProvisionalScreen(
    @StringRes nameRes: Int,
    snackbarHostState: SnackbarHostState,
) {
    val name = stringResource(nameRes)
    Scaffold(
        modifier = Modifier.semantics { paneTitle = name },
        snackbarHost = { AppSnackbarHost(snackbarHostState) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            Text(name)
        }
    }
}

@ScreenPreviews
@Composable
private fun ProvisionalScreenPreview() {
    AppTheme { ProvisionalScreen(R.string.destination_vocabulary, remember { SnackbarHostState() }) }
}
