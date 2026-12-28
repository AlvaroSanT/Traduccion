package com.translateme.alvaro.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Lo que pinta el sistema antes del primer fotograma tiene que coincidir con el tema de Compose. */
class LaunchThemeTest {
    @Test
    fun `la ventana arranca con el surface de cada tema`() {
        assertEquals(LightColors.surface.hex(), entries("values", "color")["surface"])
        assertEquals(DarkColors.surface.hex(), entries("values-night", "color")["surface"])
    }

    @Test
    fun `la ventana y la splash usan surface y ninguna variante lo cambia`() {
        val backgrounds =
            File("src/main/res")
                .listFiles { folder -> folder.name.startsWith("values") }
                .orEmpty()
                .flatMap { entries(it.name, "item").entries }
                .filter { it.key in setOf("android:windowBackground", "android:windowSplashScreenBackground") }
                .map { it.key to it.value }

        assertEquals(
            setOf(
                "android:windowBackground" to "@color/surface",
                "android:windowSplashScreenBackground" to "@color/surface",
            ),
            backgrounds.toSet(),
        )
    }

    @Test
    fun `las barras arrancan transparentes y con los iconos de cada tema`() {
        val day = entries("values", "item")
        val night = entries("values-night", "item")

        assertEquals("@android:color/transparent", day["android:statusBarColor"])
        assertEquals("@android:color/transparent", day["android:navigationBarColor"])
        listOf("android:windowLightStatusBar", "android:windowLightNavigationBar").forEach {
            assertEquals(it, "true", day[it])
            assertEquals(it, "false", night[it])
        }
    }

    private fun Color.hex() = "#%06X".format(toArgb() and 0xFFFFFF)

    private fun entries(
        folder: String,
        tag: String,
    ): Map<String, String> =
        File("src/main/res/$folder")
            .listFiles { file -> file.extension == "xml" }
            .orEmpty()
            .flatMap { file ->
                val nodes =
                    DocumentBuilderFactory
                        .newInstance()
                        .newDocumentBuilder()
                        .parse(file)
                        .getElementsByTagName(tag)
                (0 until nodes.length).map { nodes.item(it) as Element }
            }.associate { it.getAttribute("name") to it.textContent.trim() }
}
