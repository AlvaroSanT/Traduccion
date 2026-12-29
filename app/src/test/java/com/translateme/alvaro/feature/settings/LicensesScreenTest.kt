package com.translateme.alvaro.feature.settings

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.ui.components.AppScaffold
import com.translateme.alvaro.ui.navigation.ProfileKey
import com.translateme.alvaro.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private val APACHE = LicenseUi("Apache License 2.0", text = "Texto de Apache", url = "https://example.com/apache")
private val LINK_ONLY = LicenseUi("Licencia del SDK", text = null, url = "https://example.com/sdk")
private val CONTENT =
    LicensesContent(
        libraries =
            listOf(
                LibraryUi(id = "a:a", name = "Biblioteca A", version = "1.2.3", licenses = listOf(APACHE)),
                LibraryUi(id = "b:b", name = "Biblioteca B", version = null, licenses = listOf(LINK_ONLY)),
            ),
        fonts =
            listOf(
                LibraryUi(id = "onest", name = "Onest", version = "2.001", licenses = listOf(LicenseUi("OFL", "Texto de OFL", null))),
            ),
    )

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-rES-w411dp-h891dp-hdpi")
class LicensesScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var backClicks = 0

    @Test
    fun `muestra los proveedores de traduccion, las licencias de codigo abierto y la de la tipografia`() {
        show()

        listOf("Licencias y atribuciones", "Proveedores de traducción", "Tipografía", "Código abierto").forEach {
            compose.onNode(hasText(it) and isHeading()).assertIsDisplayed()
        }
        listOf("Microsoft Azure Translator", "DeepL", "Google ML Kit", "Onest 2.001", "OFL").forEach {
            compose.onNodeWithText(it).assertIsDisplayed()
        }
        listOf("Biblioteca A 1.2.3", "Apache License 2.0", "Biblioteca B", "Licencia del SDK").forEach {
            compose.onNodeWithText(it).assertIsDisplayed()
        }
    }

    @Test
    fun `tocar una biblioteca despliega y repliega el texto de su licencia`() {
        show()
        compose.onNodeWithText("Texto de Apache").assertDoesNotExist()

        compose.onNodeWithText("Biblioteca A 1.2.3").performClick()
        compose.onNodeWithText("Texto de Apache").assertIsDisplayed()

        compose.onNodeWithText("Biblioteca A 1.2.3").performClick()
        compose.onNodeWithText("Texto de Apache").assertDoesNotExist()
    }

    @Test
    fun `si no hay texto se ensena el enlace a la licencia`() {
        show()

        compose.onNodeWithText("Biblioteca B").performClick()

        compose.onNodeWithText("https://example.com/sdk").assertIsDisplayed()
    }

    @Test
    fun `la licencia desplegada sobrevive a recrear la pantalla`() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { Screen(CONTENT) }
        compose.onNodeWithText("Biblioteca A 1.2.3").performClick()

        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("Texto de Apache").assertIsDisplayed()
    }

    @Test
    fun `al recrear la pantalla la lista conserva su posicion aunque el contenido tarde en llegar`() {
        val many = CONTENT.copy(libraries = List(100) { LibraryUi("id$it", "Biblioteca $it", null, listOf(APACHE)) })
        // Como en LicensesRoute: cada vez que se crea la pantalla, empieza sin contenido.
        lateinit var content: MutableState<LicensesContent?>
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            content = remember { mutableStateOf(null) }
            Screen(content.value)
        }
        compose.runOnIdle { content.value = many }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Biblioteca 60"))

        restoration.emulateSavedInstanceStateRestore()
        compose.runOnIdle { content.value = many }

        compose.onNodeWithText("Biblioteca 60").assertIsDisplayed()
    }

    @Test
    fun `mientras se cargan TalkBack anuncia la pantalla y se puede volver`() {
        compose.setContent { Screen(content = null) }

        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Licencias y atribuciones")).assertExists()
        compose.onNodeWithContentDescription("Atrás").performClick()

        assertEquals(1, backClicks)
    }

    @Test
    fun `cada biblioteca mide 56 dp como minimo`() {
        show()

        listOf("Onest 2.001", "Biblioteca A 1.2.3", "Biblioteca B").forEach { compose.onNodeWithText(it).assertHeightIsAtLeast(56.dp) }
    }

    @Test
    @Config(qualifiers = "es-rES-w640dp-h200dp-land-hdpi", fontScale = 2f)
    fun `con poco alto y la fuente al 200 se llega a la ultima con scroll`() {
        show()

        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Biblioteca B"))

        compose.onNodeWithText("Biblioteca B").assertIsDisplayed()
    }

    private fun show() = compose.setContent { Screen(CONTENT) }

    @Composable
    private fun Screen(content: LicensesContent?) =
        AppTheme {
            AppScaffold(selected = ProfileKey, isNavigationVisible = false, onSelect = {}) {
                LicensesScreen(content, onBackClick = { backClicks++ }, SnackbarHostState())
            }
        }
}
