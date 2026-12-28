package com.translateme.alvaro.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Roles que Material no cubre. */
@Immutable
data class AppColors(
    val gameSurface: Color,
    val onGameSurface: Color,
    val onGameSurfaceVariant: Color,
    val gameAccent: Color,
    val onGameAccent: Color,
    val gameInactive: Color,
    val gameTrack: Color,
    val success: Color,
    val successContainer: Color,
    val onSuccessContainer: Color,
    val mastery: MasteryColors,
)

/** Un par por cada estado SRS. */
@Immutable
data class MasteryColors(
    val new: ColorPair,
    val learning: ColorPair,
    val review: ColorPair,
    val mastered: ColorPair,
)

@Immutable
data class ColorPair(
    val container: Color,
    val content: Color,
)

internal val LightAppColors =
    AppColors(
        gameSurface = Color(0xFF143AA8),
        onGameSurface = Color(0xFFFFFFFF),
        onGameSurfaceVariant = Color(0xFFDCE6FF),
        gameAccent = Color(0xFFFFB26B),
        onGameAccent = Color(0xFF3D1D00),
        gameInactive = Color(0xFF8FA8F0),
        gameTrack = Color(0xFFFFFFFF).copy(alpha = 0.22f),
        success = Color(0xFF1B7F4B),
        successContainer = Color(0xFFC9EED6),
        onSuccessContainer = Color(0xFF0C5B32),
        mastery =
            MasteryColors(
                new = ColorPair(container = Color(0xFFFFE1C2), content = Color(0xFF6A3400)),
                learning = ColorPair(container = Color(0xFFDCE6FF), content = Color(0xFF0F2F85)),
                review = ColorPair(container = Color(0xFFA9C1FF), content = Color(0xFF0B2468)),
                mastered = ColorPair(container = Color(0xFF143AA8), content = Color(0xFFFFFFFF)),
            ),
    )

internal val DarkAppColors =
    LightAppColors.copy(
        gameSurface = Color(0xFF1B3791),
        success = Color(0xFF7FD6A0),
        successContainer = Color(0xFF17492F),
        onSuccessContainer = Color(0xFFC9EED6),
        mastery =
            MasteryColors(
                new = ColorPair(container = Color(0xFF5A3510), content = Color(0xFFFFDDB8)),
                learning = ColorPair(container = Color(0xFF1E3A8A), content = Color(0xFFDCE6FF)),
                review = ColorPair(container = Color(0xFF3D5FBF), content = Color(0xFFFFFFFF)),
                mastered = ColorPair(container = Color(0xFFA9C1FF), content = Color(0xFF0A2468)),
            ),
    )

val LocalAppColors = staticCompositionLocalOf<AppColors> { error("Falta AppTheme") }
