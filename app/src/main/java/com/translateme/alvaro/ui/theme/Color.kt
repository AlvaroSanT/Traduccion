package com.translateme.alvaro.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

private val White = Color(0xFFFFFFFF)

private val LightPrimary = Color(0xFF1B4DDB)
private val LightSurface = Color(0xFFF4F7FF)
private val LightOnSurface = Color(0xFF0E1B3D)
private val LightSurfaceBright = White
private val LightSurfaceContainer = Color(0xFFE6EDFD)

private val DarkPrimary = Color(0xFFA9C1FF)
private val DarkOnPrimary = Color(0xFF0A2468)
private val DarkSurface = Color(0xFF0B1226)
private val DarkOnSurface = Color(0xFFE3E9FB)
private val DarkSurfaceBright = Color(0xFF1A2544)
private val DarkSurfaceContainer = Color(0xFF131C36)

// Los roles `*Fixed` valen lo mismo en los dos temas.
private val PrimaryFixed = Color(0xFFDCE6FF)
private val PrimaryFixedDim = Color(0xFFA9C1FF)
private val OnPrimaryFixed = Color(0xFF0A2468)
private val OnPrimaryFixedVariant = Color(0xFF0F2F85)
private val SecondaryFixed = Color(0xFFBFD0FF)
private val TertiaryFixed = Color(0xFFFFE1C2)
private val TertiaryFixedDim = Color(0xFFFFB26B)
private val OnTertiaryFixed = Color(0xFF3D1D00)
private val OnTertiaryFixedVariant = Color(0xFF6A3400)

internal val LightColors =
    lightColorScheme(
        primary = LightPrimary,
        onPrimary = White,
        primaryContainer = Color(0xFFDCE6FF),
        onPrimaryContainer = Color(0xFF0F2F85),
        inversePrimary = Color(0xFFFFB26B),
        secondary = LightPrimary,
        onSecondary = White,
        secondaryContainer = Color(0xFFBFD0FF),
        onSecondaryContainer = Color(0xFF0B2468),
        tertiary = Color(0xFF8A4B00),
        onTertiary = White,
        tertiaryContainer = Color(0xFFFFE1C2),
        onTertiaryContainer = Color(0xFF6A3400),
        background = LightSurface,
        onBackground = LightOnSurface,
        surface = LightSurface,
        onSurface = LightOnSurface,
        surfaceVariant = LightSurfaceContainer,
        onSurfaceVariant = Color(0xFF4A5A82),
        surfaceTint = Color.Transparent,
        inverseSurface = Color(0xFF1D2B52),
        inverseOnSurface = White,
        error = Color(0xFFB3261E),
        onError = White,
        errorContainer = Color(0xFFFFDAD6),
        onErrorContainer = Color(0xFF8C1117),
        outline = Color(0xFF7D8DB5),
        outlineVariant = Color(0xFFB9C6E4),
        scrim = Color(0xFF0E1B3D),
        surfaceBright = LightSurfaceBright,
        surfaceContainer = LightSurfaceContainer,
        surfaceContainerHigh = LightSurfaceBright,
        surfaceContainerHighest = LightSurfaceBright,
        surfaceContainerLow = LightSurface,
        surfaceContainerLowest = LightSurface,
        surfaceDim = LightSurfaceContainer,
        primaryFixed = PrimaryFixed,
        primaryFixedDim = PrimaryFixedDim,
        onPrimaryFixed = OnPrimaryFixed,
        onPrimaryFixedVariant = OnPrimaryFixedVariant,
        secondaryFixed = SecondaryFixed,
        secondaryFixedDim = PrimaryFixedDim,
        onSecondaryFixed = OnPrimaryFixed,
        onSecondaryFixedVariant = OnPrimaryFixedVariant,
        tertiaryFixed = TertiaryFixed,
        tertiaryFixedDim = TertiaryFixedDim,
        onTertiaryFixed = OnTertiaryFixed,
        onTertiaryFixedVariant = OnTertiaryFixedVariant,
    )

internal val DarkColors =
    darkColorScheme(
        primary = DarkPrimary,
        onPrimary = DarkOnPrimary,
        primaryContainer = Color(0xFF1E3A8A),
        onPrimaryContainer = Color(0xFFDCE6FF),
        inversePrimary = Color(0xFF8A4B00),
        secondary = DarkPrimary,
        onSecondary = DarkOnPrimary,
        secondaryContainer = Color(0xFF2A4387),
        onSecondaryContainer = Color(0xFFDCE6FF),
        tertiary = Color(0xFFFFB26B),
        onTertiary = Color(0xFF3D1D00),
        tertiaryContainer = Color(0xFF5A3510),
        onTertiaryContainer = Color(0xFFFFDDB8),
        background = DarkSurface,
        onBackground = DarkOnSurface,
        surface = DarkSurface,
        onSurface = DarkOnSurface,
        surfaceVariant = DarkSurfaceContainer,
        onSurfaceVariant = Color(0xFFA9B6D8),
        surfaceTint = Color.Transparent,
        inverseSurface = Color(0xFFE3E9FB),
        inverseOnSurface = Color(0xFF0E1B3D),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF7A1A17),
        onErrorContainer = Color(0xFFFFDAD6),
        outline = Color(0xFF7081AD),
        outlineVariant = Color(0xFF35436B),
        scrim = Color(0xFF000000),
        surfaceBright = DarkSurfaceBright,
        surfaceContainer = DarkSurfaceContainer,
        surfaceContainerHigh = DarkSurfaceBright,
        surfaceContainerHighest = DarkSurfaceBright,
        surfaceContainerLow = DarkSurface,
        surfaceContainerLowest = DarkSurface,
        surfaceDim = DarkSurfaceContainer,
        primaryFixed = PrimaryFixed,
        primaryFixedDim = PrimaryFixedDim,
        onPrimaryFixed = OnPrimaryFixed,
        onPrimaryFixedVariant = OnPrimaryFixedVariant,
        secondaryFixed = SecondaryFixed,
        secondaryFixedDim = PrimaryFixedDim,
        onSecondaryFixed = OnPrimaryFixed,
        onSecondaryFixedVariant = OnPrimaryFixedVariant,
        tertiaryFixed = TertiaryFixed,
        tertiaryFixedDim = TertiaryFixedDim,
        onTertiaryFixed = OnTertiaryFixed,
        onTertiaryFixedVariant = OnTertiaryFixedVariant,
    )
