package com.translateme.alvaro.ui.components

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.toSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import sergio.sastre.composable.preview.scanner.android.AndroidComposablePreviewScanner
import sergio.sastre.composable.preview.scanner.android.AndroidPreviewInfo
import sergio.sastre.composable.preview.scanner.core.preview.ComposablePreview

/** Recorre las previews de los componentes con la fuente al 200 %. La ventana es alta para que quepan todos sus estados. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-rES-w360dp-h3000dp-hdpi")
class LargeFontTest {
    @get:Rule
    val compose = createComposeRule()

    private val previews: List<ComposablePreview<AndroidPreviewInfo>> =
        AndroidComposablePreviewScanner()
            .scanPackageTrees("com.translateme.alvaro.ui.components")
            .includePrivatePreviews()
            .getPreviews()
            .filter { it.previewInfo.name == "Fuente 200" }

    @Test
    fun `ningun texto se corta ni se solapa con la fuente al 200`() {
        assertTrue("No se ha encontrado ninguna preview", previews.isNotEmpty())
        var current by mutableStateOf(previews.first())
        // Las cargas no terminan nunca: el reloj avanza a mano.
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f)) {
                key(current) { current() }
            }
        }

        previews.forEach { preview ->
            Snapshot.withMutableSnapshot { current = preview }
            compose.mainClock.advanceTimeBy(1_000)
            val nodes = compose.onAllNodes(HAS_TEXT_LAYOUT, useUnmergedTree = true).fetchSemanticsNodes()
            nodes.forEach { assertFalse("Se corta en ${preview.methodName}: ${it.text()}", it.layout().isCut()) }

            // El nodo de un campo abarca también su etiqueta y sus iconos.
            val texts = nodes.filter { SemanticsActions.SetText !in it.config }
            texts.forEachIndexed { index, node ->
                assertEquals("Se sale en ${preview.methodName}: ${node.text()}", node.size.toSize(), node.boundsInRoot.size)
                texts.drop(index + 1).forEach { other ->
                    val overlap = node.boundsInRoot.overlaps(other.boundsInRoot)
                    assertFalse("Se solapan en ${preview.methodName}: ${node.text()} y ${other.text()}", overlap)
                }
            }
        }
    }

    /** `didOverflowWidth` no sirve: compara con el ancho disponible, no con el que ocupa el texto. */
    private fun TextLayoutResult.isCut() =
        didOverflowHeight || (0 until lineCount).any { isLineEllipsized(it) || getLineRight(it) - getLineLeft(it) > size.width + ROUNDING }

    private fun SemanticsNode.text() = layout().layoutInput.text

    private fun SemanticsNode.layout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        config[SemanticsActions.GetTextLayoutResult].action!!(results)
        return results.single()
    }

    private companion object {
        /** El borde de cada línea se redondea por los dos lados. */
        const val ROUNDING = 2

        val HAS_TEXT_LAYOUT = SemanticsMatcher("tiene texto") { it.config.getOrNull(SemanticsActions.GetTextLayoutResult) != null }
    }
}
