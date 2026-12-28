package com.translateme.alvaro.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.junit.Assert.assertEquals
import org.junit.Test

/** Los valores esperados están copiados de design-system §2 y §3. */
class TypeAndShapeTest {
    @Test
    fun `cada estilo de texto tiene su tamano linea y peso`() =
        with(AppTypography) {
            assertStyle(displayLarge, 72, 80, 700)
            assertStyle(displayMedium, 48, 56, 700)
            assertStyle(displaySmall, 44, 52, 700)
            assertStyle(headlineMedium, 28, 36, 700)
            assertStyle(headlineSmall, 24, 32, 700)
            assertStyle(titleLarge, 22, 28, 700)
            assertStyle(titleMedium, 18, 24, 600)
            assertStyle(titleSmall, 16, 22, 700)
            assertStyle(bodyLarge, 17, 24, 400)
            assertStyle(bodyMedium, 15, 20, 400)
            assertStyle(bodySmall, 14, 20, 400)
            assertStyle(labelLarge, 16, 20, 600)
            assertStyle(labelMedium, 14, 18, 500)
            assertStyle(labelSmall, 13, 16, 600)
        }

    @Test
    fun `todos los estilos usan Onest`() {
        val styles =
            with(AppTypography) {
                listOf(displayLarge, displayMedium, displaySmall, headlineLarge, headlineMedium, headlineSmall) +
                    listOf(titleLarge, titleMedium, titleSmall, bodyLarge, bodyMedium, bodySmall) +
                    listOf(labelLarge, labelMedium, labelSmall)
            }

        assertEquals(setOf(Onest), styles.map { it.fontFamily }.toSet())
    }

    @Test
    fun `cada forma tiene su radio`() {
        assertEquals(RoundedCornerShape(8.dp), AppShapes.extraSmall)
        assertEquals(RoundedCornerShape(12.dp), AppShapes.small)
        assertEquals(RoundedCornerShape(16.dp), AppShapes.medium)
        assertEquals(RoundedCornerShape(20.dp), AppShapes.large)
        assertEquals(RoundedCornerShape(28.dp), AppShapes.extraLarge)
        assertEquals(RoundedCornerShape(36.dp), AppShapes.game)
        assertEquals(CircleShape, AppShapes.full)
    }

    @Test
    fun `cada espacio tiene su medida`() =
        with(AppSpacing()) {
            assertEquals(listOf(4.dp, 8.dp, 12.dp, 16.dp, 24.dp, 32.dp), listOf(xs, s, m, l, xl, xxl))
        }

    private fun assertStyle(
        style: TextStyle,
        size: Int,
        line: Int,
        weight: Int,
    ) = assertEquals(
        Triple(size.sp, line.sp, FontWeight(weight)),
        Triple(style.fontSize, style.lineHeight, style.fontWeight),
    )
}
