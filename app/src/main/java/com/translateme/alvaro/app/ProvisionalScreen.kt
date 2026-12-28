package com.translateme.alvaro.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.translateme.alvaro.R
import com.translateme.alvaro.ui.components.ScreenPreviews
import com.translateme.alvaro.ui.theme.AppTheme

/** Contenido provisional: la navegación llega en US-12. */
@Composable
internal fun ProvisionalScreen() {
    Surface(modifier = Modifier.fillMaxSize()) {
        Box(contentAlignment = Alignment.Center) {
            Text(text = stringResource(R.string.app_name))
        }
    }
}

@ScreenPreviews
@Composable
private fun ProvisionalScreenPreview() {
    AppTheme { ProvisionalScreen() }
}
