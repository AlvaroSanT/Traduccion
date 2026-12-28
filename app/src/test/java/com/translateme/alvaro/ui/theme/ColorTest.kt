package com.translateme.alvaro.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Los valores esperados están copiados de design-system §1. */
class ColorTest {
    @Test
    fun `el tema claro usa la paleta clara`() =
        assertPalette(
            LightColors,
            "primary" to 0xFF1B4DDB,
            "onPrimary" to 0xFFFFFFFF,
            "primaryContainer" to 0xFFDCE6FF,
            "onPrimaryContainer" to 0xFF0F2F85,
            "secondary" to 0xFF1B4DDB,
            "onSecondary" to 0xFFFFFFFF,
            "secondaryContainer" to 0xFFBFD0FF,
            "onSecondaryContainer" to 0xFF0B2468,
            "tertiary" to 0xFF8A4B00,
            "onTertiary" to 0xFFFFFFFF,
            "tertiaryContainer" to 0xFFFFE1C2,
            "onTertiaryContainer" to 0xFF6A3400,
            "error" to 0xFFB3261E,
            "onError" to 0xFFFFFFFF,
            "errorContainer" to 0xFFFFDAD6,
            "onErrorContainer" to 0xFF8C1117,
            "background" to 0xFFF4F7FF,
            "surface" to 0xFFF4F7FF,
            "onBackground" to 0xFF0E1B3D,
            "onSurface" to 0xFF0E1B3D,
            "onSurfaceVariant" to 0xFF4A5A82,
            "surfaceBright" to 0xFFFFFFFF,
            "surfaceContainer" to 0xFFE6EDFD,
            "surfaceContainerLowest" to 0xFFF4F7FF,
            "surfaceContainerLow" to 0xFFF4F7FF,
            "surfaceContainerHigh" to 0xFFFFFFFF,
            "surfaceContainerHighest" to 0xFFFFFFFF,
            "surfaceDim" to 0xFFE6EDFD,
            "surfaceTint" to 0x00000000,
            "outline" to 0xFF7D8DB5,
            "outlineVariant" to 0xFFB9C6E4,
            "inverseSurface" to 0xFF1D2B52,
            "inverseOnSurface" to 0xFFFFFFFF,
            "inversePrimary" to 0xFFFFB26B,
            "scrim" to 0xFF0E1B3D,
        )

    @Test
    fun `el tema oscuro usa la paleta oscura`() =
        assertPalette(
            DarkColors,
            "primary" to 0xFFA9C1FF,
            "onPrimary" to 0xFF0A2468,
            "primaryContainer" to 0xFF1E3A8A,
            "onPrimaryContainer" to 0xFFDCE6FF,
            "secondary" to 0xFFA9C1FF,
            "onSecondary" to 0xFF0A2468,
            "secondaryContainer" to 0xFF2A4387,
            "onSecondaryContainer" to 0xFFDCE6FF,
            "tertiary" to 0xFFFFB26B,
            "onTertiary" to 0xFF3D1D00,
            "tertiaryContainer" to 0xFF5A3510,
            "onTertiaryContainer" to 0xFFFFDDB8,
            "error" to 0xFFFFB4AB,
            "onError" to 0xFF690005,
            "errorContainer" to 0xFF7A1A17,
            "onErrorContainer" to 0xFFFFDAD6,
            "background" to 0xFF0B1226,
            "surface" to 0xFF0B1226,
            "onBackground" to 0xFFE3E9FB,
            "onSurface" to 0xFFE3E9FB,
            "onSurfaceVariant" to 0xFFA9B6D8,
            "surfaceBright" to 0xFF1A2544,
            "surfaceContainer" to 0xFF131C36,
            "surfaceContainerLowest" to 0xFF0B1226,
            "surfaceContainerLow" to 0xFF0B1226,
            "surfaceContainerHigh" to 0xFF1A2544,
            "surfaceContainerHighest" to 0xFF1A2544,
            "surfaceDim" to 0xFF131C36,
            "surfaceTint" to 0x00000000,
            "outline" to 0xFF7081AD,
            "outlineVariant" to 0xFF35436B,
            "inverseSurface" to 0xFFE3E9FB,
            "inverseOnSurface" to 0xFF0E1B3D,
            "inversePrimary" to 0xFF8A4B00,
            "scrim" to 0xFF000000,
        )

    @Test
    fun `ningun rol se queda con el valor por defecto de Material`() {
        val palette =
            (
                LightColors.roles().filterKeys(::isDocumented) +
                    DarkColors.roles().filterKeys(::isDocumented).mapKeys { "dark ${it.key}" }
            ).values
        val strays = listOf(LightColors, DarkColors).flatMap { it.roles().entries }.filter { it.value !in palette }

        assertEquals(emptyList<Any>(), strays)
    }

    @Test
    fun `los roles que no usa el diseno tambien salen de la paleta`() {
        assertEquals(LightColors.surfaceContainer, LightColors.surfaceVariant)
        assertEquals(DarkColors.surfaceContainer, DarkColors.surfaceVariant)
        listOf(LightColors, DarkColors).forEach { scheme ->
            assertPalette(
                scheme,
                "primaryFixed" to 0xFFDCE6FF,
                "primaryFixedDim" to 0xFFA9C1FF,
                "onPrimaryFixed" to 0xFF0A2468,
                "onPrimaryFixedVariant" to 0xFF0F2F85,
                "secondaryFixed" to 0xFFBFD0FF,
                "secondaryFixedDim" to 0xFFA9C1FF,
                "onSecondaryFixed" to 0xFF0A2468,
                "onSecondaryFixedVariant" to 0xFF0F2F85,
                "tertiaryFixed" to 0xFFFFE1C2,
                "tertiaryFixedDim" to 0xFFFFB26B,
                "onTertiaryFixed" to 0xFF3D1D00,
                "onTertiaryFixedVariant" to 0xFF6A3400,
            )
        }
    }

    @Test
    fun `los roles propios del tema claro son los del sistema de diseno`() {
        assertGameColors(LightAppColors, gameSurface = Color(0xFF143AA8))
        assertEquals(Color(0xFF1B7F4B), LightAppColors.success)
        assertEquals(Color(0xFFC9EED6), LightAppColors.successContainer)
        assertEquals(Color(0xFF0C5B32), LightAppColors.onSuccessContainer)
        assertEquals(
            MasteryColors(
                new = ColorPair(Color(0xFFFFE1C2), Color(0xFF6A3400)),
                learning = ColorPair(Color(0xFFDCE6FF), Color(0xFF0F2F85)),
                review = ColorPair(Color(0xFFA9C1FF), Color(0xFF0B2468)),
                mastered = ColorPair(Color(0xFF143AA8), Color(0xFFFFFFFF)),
            ),
            LightAppColors.mastery,
        )
    }

    @Test
    fun `los roles propios del tema oscuro son los del sistema de diseno`() {
        assertGameColors(DarkAppColors, gameSurface = Color(0xFF1B3791))
        assertEquals(Color(0xFF7FD6A0), DarkAppColors.success)
        assertEquals(Color(0xFF17492F), DarkAppColors.successContainer)
        assertEquals(Color(0xFFC9EED6), DarkAppColors.onSuccessContainer)
        assertEquals(
            MasteryColors(
                new = ColorPair(Color(0xFF5A3510), Color(0xFFFFDDB8)),
                learning = ColorPair(Color(0xFF1E3A8A), Color(0xFFDCE6FF)),
                review = ColorPair(Color(0xFF3D5FBF), Color(0xFFFFFFFF)),
                mastered = ColorPair(Color(0xFFA9C1FF), Color(0xFF0A2468)),
            ),
            DarkAppColors.mastery,
        )
    }

    @Test
    fun `el texto se lee en los dos temas`() {
        listOf(LightColors to LightAppColors, DarkColors to DarkAppColors).forEach { (scheme, app) ->
            val pairs =
                with(scheme) {
                    listOf(
                        ColorPair(primary, onPrimary),
                        ColorPair(primaryContainer, onPrimaryContainer),
                        ColorPair(secondaryContainer, onSecondaryContainer),
                        ColorPair(tertiary, onTertiary),
                        ColorPair(tertiaryContainer, onTertiaryContainer),
                        ColorPair(error, onError),
                        ColorPair(errorContainer, onErrorContainer),
                        ColorPair(surface, onSurface),
                        ColorPair(surface, onSurfaceVariant),
                        ColorPair(surface, error),
                        ColorPair(surfaceBright, onSurfaceVariant),
                        ColorPair(surfaceContainer, onSurfaceVariant),
                        ColorPair(surfaceVariant, onSurfaceVariant),
                        ColorPair(inverseSurface, inverseOnSurface),
                        ColorPair(inverseSurface, inversePrimary),
                        ColorPair(app.gameSurface, app.onGameSurface),
                        ColorPair(app.gameSurface, app.onGameSurfaceVariant),
                        ColorPair(app.gameAccent, app.onGameAccent),
                        ColorPair(app.successContainer, app.onSuccessContainer),
                    )
                } + with(app.mastery) { listOf(new, learning, review, mastered) }

            pairs.forEach { assertTrue("$it: ${contrast(it)}", contrast(it) >= 4.5f) }
            assertTrue(contrast(ColorPair(scheme.surface, scheme.outline)) >= 3f)
        }
    }

    @Test
    fun `el codigo no usa color dinamico`() {
        val sources = File("src").walk().filter { it.extension == "kt" && !it.path.startsWith("src/test") }.toList()
        assertTrue(sources.isNotEmpty())

        assertEquals(emptyList<File>(), sources.filter { Regex("dynamic(Light|Dark)ColorScheme").containsMatchIn(it.readText()) })
    }

    private fun assertPalette(
        scheme: ColorScheme,
        vararg expected: Pair<String, Long>,
    ) {
        val roles = scheme.roles()
        assertEquals(expected.associate { (role, argb) -> role to Color(argb) }, expected.associate { (role, _) -> role to roles[role] })
    }

    private fun assertGameColors(
        colors: AppColors,
        gameSurface: Color,
    ) {
        assertEquals(gameSurface, colors.gameSurface)
        assertEquals(Color(0xFFFFFFFF), colors.onGameSurface)
        assertEquals(Color(0xFFDCE6FF), colors.onGameSurfaceVariant)
        assertEquals(Color(0xFFFFB26B), colors.gameAccent)
        assertEquals(Color(0xFF3D1D00), colors.onGameAccent)
        assertEquals(Color(0xFF8FA8F0), colors.gameInactive)
        assertEquals(Color(0xFFFFFFFF).copy(alpha = 0.22f), colors.gameTrack)
    }

    private fun isDocumented(role: String) = !role.contains("Fixed") && role != "surfaceVariant"

    /** Todos los roles, por nombre. `Color` es una clase inline: sus getters devuelven un `long` y llevan un sufijo. */
    private fun ColorScheme.roles(): Map<String, Color> =
        ColorScheme::class.java.methods
            .filter { it.name.startsWith("get") && it.parameterCount == 0 && it.returnType == Long::class.javaPrimitiveType }
            .associate { getter ->
                val role =
                    getter.name
                        .removePrefix("get")
                        .substringBefore('-')
                        .replaceFirstChar(Char::lowercase)
                role to Color((getter.invoke(this) as Long).toULong())
            }

    private fun contrast(pair: ColorPair): Float {
        val container = pair.container.luminance()
        val content = pair.content.compositeOver(pair.container).luminance()
        return (maxOf(container, content) + 0.05f) / (minOf(container, content) + 0.05f)
    }
}
