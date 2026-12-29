package com.translateme.alvaro.ui.components

import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.window.core.layout.WindowSizeClass
import androidx.window.core.layout.WindowSizeClass.Companion.HEIGHT_DP_MEDIUM_LOWER_BOUND
import androidx.window.core.layout.WindowSizeClass.Companion.WIDTH_DP_EXPANDED_LOWER_BOUND
import androidx.window.core.layout.WindowSizeClass.Companion.WIDTH_DP_MEDIUM_LOWER_BOUND

/** La única clasificación de ventanas de la app. Ninguna pantalla mira la orientación ni el dispositivo. */
enum class AppLayout {
    /** Menos de 600 dp de ancho: móvil en vertical. */
    COMPACT,

    /** Desde 600 dp de ancho y menos de 480 de alto: móvil en horizontal. */
    SHORT,

    /** De 600 a 839 dp de ancho: tablet en vertical. */
    MEDIUM,

    /** Desde 840 dp de ancho: tablet en horizontal. */
    EXPANDED,
}

val LocalAppLayout = staticCompositionLocalOf<AppLayout> { error("Falta ProvideAppLayout") }

/** Para las pilas que no usan [AppScaffold], que ya lo pone en la suya. */
@Composable
fun ProvideAppLayout(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalAppLayout provides appLayoutOf(currentWindowAdaptiveInfoV2().windowSizeClass), content)

fun appLayoutOf(window: WindowSizeClass): AppLayout =
    when {
        !window.isWidthAtLeastBreakpoint(WIDTH_DP_MEDIUM_LOWER_BOUND) -> AppLayout.COMPACT
        !window.isHeightAtLeastBreakpoint(HEIGHT_DP_MEDIUM_LOWER_BOUND) -> AppLayout.SHORT
        !window.isWidthAtLeastBreakpoint(WIDTH_DP_EXPANDED_LOWER_BOUND) -> AppLayout.MEDIUM
        else -> AppLayout.EXPANDED
    }
