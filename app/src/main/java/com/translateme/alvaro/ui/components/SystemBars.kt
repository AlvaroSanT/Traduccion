package com.translateme.alvaro.ui.components

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * Iconos claros en las barras del sistema mientras se ve una pantalla sobre `gameSurface`, también en el tema claro.
 * [navigationBar] es `false` si debajo de esa barra no está `gameSurface`.
 */
@Composable
fun LightSystemBarIcons(navigationBar: Boolean = true) {
    val window = LocalActivity.current?.window ?: return
    val view = LocalView.current
    DisposableEffect(window, view, navigationBar) {
        val bars = WindowCompat.getInsetsController(window, view)
        val hadDarkStatusIcons = bars.isAppearanceLightStatusBars
        val hadDarkNavigationIcons = bars.isAppearanceLightNavigationBars
        bars.isAppearanceLightStatusBars = false
        if (navigationBar) bars.isAppearanceLightNavigationBars = false
        onDispose {
            bars.isAppearanceLightStatusBars = hadDarkStatusIcons
            bars.isAppearanceLightNavigationBars = hadDarkNavigationIcons
        }
    }
}
