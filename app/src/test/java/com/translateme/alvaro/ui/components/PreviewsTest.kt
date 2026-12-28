package com.translateme.alvaro.ui.components

import android.content.res.Configuration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import sergio.sastre.composable.preview.scanner.android.AndroidComposablePreviewScanner
import sergio.sastre.composable.preview.scanner.android.AndroidPreviewInfo
import sergio.sastre.composable.preview.scanner.core.preview.ComposablePreview

/** Cada preview da una captura: lo que falte aquí, no se compara. */
@RunWith(RobolectricTestRunner::class)
class PreviewsTest {
    private val previews: Map<String, List<AndroidPreviewInfo>> =
        AndroidComposablePreviewScanner()
            .scanPackageTrees("com.translateme.alvaro")
            .includePrivatePreviews()
            .getPreviews()
            .groupBy(
                { preview: ComposablePreview<AndroidPreviewInfo> -> "${preview.declaringClass}.${preview.methodName}" },
                { it.previewInfo },
            )

    @Test
    fun `cada preview tiene claro, oscuro y fuente al 200`() {
        assertTrue("No se ha encontrado ninguna preview", previews.isNotEmpty())
        previews.forEach { (name, infos) ->
            val basic = infos.filter { it.device.isEmpty() }
            assertEquals(name, listOf("Claro", "Fuente 200", "Oscuro"), basic.map { it.name }.sorted())
            assertEquals(name, 2f, basic.single { it.name == "Fuente 200" }.fontScale)
            assertTrue(name, basic.single { it.name == "Oscuro" }.isNight())
            assertTrue(name, basic.filter { it.name != "Oscuro" }.none { it.isNight() })
        }
    }

    @Test
    fun `cada pantalla tiene ademas los cuatro AppLayout`() {
        val screens = previews.filterKeys { it.endsWith("ScreenPreview") }

        assertTrue("No se ha encontrado ninguna pantalla", screens.isNotEmpty())
        screens.forEach { (name, infos) ->
            val layouts = infos.filter { it.device.isNotEmpty() }
            assertEquals(name, listOf("COMPACT", "EXPANDED", "MEDIUM", "SHORT"), layouts.map { it.name }.sorted())
            layouts.forEach { assertEquals(name, it.name, it.layout()) }
        }
    }

    private fun AndroidPreviewInfo.isNight() = uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES

    /** Los límites de screens.md §2. */
    private fun AndroidPreviewInfo.layout(): String {
        val (width, height) =
            listOf("width", "height").map { side ->
                Regex("$side=(\\d+)dp")
                    .find(device)!!
                    .groupValues[1]
                    .toInt()
            }
        return when {
            width < 600 -> "COMPACT"
            height < 480 -> "SHORT"
            width < 840 -> "MEDIUM"
            else -> "EXPANDED"
        }
    }
}
