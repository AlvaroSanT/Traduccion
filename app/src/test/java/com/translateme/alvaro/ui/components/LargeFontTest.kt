package com.translateme.alvaro.ui.components

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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
@Config(qualifiers = "w360dp-h3000dp-hdpi")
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
            current = preview
            compose.mainClock.advanceTimeBy(1_000)
            val texts = compose.onAllNodes(HAS_TEXT_LAYOUT, useUnmergedTree = true).fetchSemanticsNodes()

            texts.forEach { node ->
                val name = "${preview.methodName}: ${node.layout().layoutInput.text}"
                assertFalse("Se corta $name", node.layout().hasVisualOverflow)
                assertEquals("Se sale $name", node.size.toSize(), node.boundsInRoot.size)
            }
            texts.forEachIndexed { index, node ->
                texts.drop(index + 1).forEach { other ->
                    val overlap = node.boundsInRoot.overlaps(other.boundsInRoot)
                    assertFalse("Se solapan en ${preview.methodName}: ${node.layout().layoutInput.text}", overlap)
                }
            }
        }
    }

    private fun SemanticsNode.layout(): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        config[SemanticsActions.GetTextLayoutResult].action!!(results)
        return results.single()
    }

    private companion object {
        val HAS_TEXT_LAYOUT = SemanticsMatcher("tiene texto") { it.config.getOrNull(SemanticsActions.GetTextLayoutResult) != null }
    }
}
