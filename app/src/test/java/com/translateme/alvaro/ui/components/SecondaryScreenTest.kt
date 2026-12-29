package com.translateme.alvaro.ui.components

import androidx.compose.foundation.lazy.items
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.ui.navigation.ProfileKey
import com.translateme.alvaro.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs

private const val LONG_TITLE = "Licencias y atribuciones"

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-rES-w360dp-h640dp-hdpi")
class SecondaryScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val title get() = compose.onNode(isHeading())
    private val back get() = compose.onNodeWithContentDescription("Atrás")

    @Test
    fun `el titulo va en la barra, centrado y a la altura de la flecha`() {
        show("Ajustes")

        assertTitleInBar()
    }

    @Test
    fun `un titulo largo tambien va centrado y no pisa la flecha`() {
        show(LONG_TITLE)

        assertTitleInBar()
    }

    @Test
    @Config(fontScale = 2f)
    fun `con la fuente al 200 la barra crece y el titulo no se corta`() {
        show(LONG_TITLE)

        assertTitleInBar()
        val layouts = mutableListOf<TextLayoutResult>()
        title.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        assertFalse(layouts.single().hasVisualOverflow)
        val titleBounds = title.getBoundsInRoot()
        assertTrue(titleBounds.top >= 0.dp)
        assertTrue(compose.onNodeWithText("Fila 0").getBoundsInRoot().top >= titleBounds.bottom)
    }

    @Test
    @Config(qualifiers = "es-rES-w360dp-h640dp-xxhdpi")
    fun `las letras del titulo quedan a la misma altura que la flecha`() {
        show("H")

        assertInkCentered()
    }

    @Test
    @Config(qualifiers = "es-rES-w360dp-h640dp-xxhdpi", fontScale = 2f)
    fun `con dos lineas al 200 el bloque de letras tambien queda a la altura de la flecha`() {
        show("HHHHHHHH HHHHHHHH")

        assertInkCentered()
    }

    @Test
    fun `el titulo sigue a la vista al bajar por la lista`() {
        show("Ajustes")

        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Fila 90"))

        title.assertIsDisplayed()
    }

    private fun assertTitleInBar() {
        val titleBounds = title.getBoundsInRoot()
        val backBounds = back.getBoundsInRoot()
        assertEquals(backBounds.centerY, titleBounds.centerY, 1f)
        assertEquals(compose.onRoot().getBoundsInRoot().centerX, titleBounds.centerX, 1f)
        assertTrue(titleBounds.left >= backBounds.right)
    }

    /** Compara lo pintado, no las cajas: la fuente no reparte igual el hueco de arriba y el de abajo. */
    private fun assertInkCentered() {
        val screen = compose.onRoot().captureToImage().toPixelMap()
        assertEquals(screen.inkCenterY(back.getBoundsInRoot()), screen.inkCenterY(title.getBoundsInRoot()), 1f)
    }

    /** Centro vertical, en píxeles, de lo que no es fondo dentro de [bounds]. */
    private fun PixelMap.inkCenterY(bounds: DpRect): Float =
        with(compose.density) {
            val columns = bounds.left.roundToPx() until bounds.right.roundToPx()
            val rows =
                (bounds.top.roundToPx() until bounds.bottom.roundToPx()).filter { y ->
                    columns.any { x -> abs(this@inkCenterY[x, y].luminance() - this@inkCenterY[0, 0].luminance()) > 0.4f }
                }
            (rows.first() + rows.last() + 1) / 2f
        }

    private val DpRect.centerX get() = (left + right).value / 2
    private val DpRect.centerY get() = (top + bottom).value / 2

    private fun show(title: String) =
        compose.setContent {
            AppTheme {
                AppScaffold(selected = ProfileKey, isNavigationVisible = false, onSelect = {}) {
                    SecondaryScreen(title, onBackClick = {}, SnackbarHostState()) {
                        items(List(100) { "Fila $it" }) { Text(it) }
                    }
                }
            }
        }
}
