package com.translateme.alvaro.feature.language

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.ui.components.LanguageUi
import com.translateme.alvaro.ui.components.ProvideAppLayout
import com.translateme.alvaro.ui.theme.AppTheme
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val TITLE = "¿Qué idioma estás aprendiendo?"
private const val SEARCH = "Buscar idioma"

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-rES-w411dp-h891dp-hdpi")
class LanguagePickerScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val searchField = TextFieldState()
    private val events = mutableListOf<LanguagePickerEvent>()
    private var state by mutableStateOf(LanguagePickerUiState(List(58) { LanguageUi("code$it", "Idioma $it") }.toImmutableList()))

    @Test
    fun `muestra el titulo, la busqueda y los idiomas, sin flecha de volver ni Tus idiomas`() {
        show()

        compose.onNode(hasText(TITLE) and isHeading()).assertIsDisplayed()
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, TITLE)).assertExists()
        compose.onNodeWithContentDescription(SEARCH).assertIsDisplayed()
        compose.onNode(hasText("Todos los idiomas") and isHeading()).assertIsDisplayed()
        compose.onNodeWithText("Idioma 0").assertIsDisplayed()
        compose.onNodeWithContentDescription("Atrás").assertDoesNotExist()
        compose.onNodeWithText("Tus idiomas").assertDoesNotExist()
    }

    @Test
    fun `tocar un idioma lo elige, y su fila mide 56 dp como minimo`() {
        show()

        compose.onNodeWithText("Idioma 1").assertHeightIsAtLeast(56.dp).performClick()

        assertEquals(listOf<LanguagePickerEvent>(LanguagePickerEvent.LanguageSelected("code1")), events)
    }

    @Test
    fun `sin coincidencias dice que se ha buscado`() {
        show()

        compose.onNodeWithContentDescription(SEARCH).performTextInput("klingon ")
        state = LanguagePickerUiState(hasNoResults = true)

        compose.onNodeWithText("Ningún idioma coincide con «klingon»").assertIsDisplayed()
        compose.onNodeWithText("Todos los idiomas").assertDoesNotExist()
    }

    @Test
    fun `la busqueda sigue a la vista al bajar por la lista`() {
        show()

        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Idioma 57"))

        compose.onNodeWithText("Idioma 57").assertIsDisplayed()
        compose.onNodeWithContentDescription(SEARCH).assertIsDisplayed()
    }

    @Test
    fun `al buscar desde abajo se ven los primeros resultados`() {
        show()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Idioma 57"))

        compose.onNodeWithContentDescription(SEARCH).performTextInput("i")

        compose.onNodeWithText("Idioma 0").assertIsDisplayed()
    }

    @Test
    fun `la posicion de la lista sobrevive a recrear la pantalla`() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { Screen() }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Idioma 40"))

        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("Idioma 40").assertIsDisplayed()
    }

    @Test
    fun `si no se puede guardar avisa y confirma el aviso al cerrarse`() {
        show()

        state = state.copy(showUnexpectedError = true)
        compose.onNodeWithText("Algo ha fallado. Inténtalo de nuevo.").assertIsDisplayed()

        compose.mainClock.advanceTimeBy(15_000)
        compose.waitForIdle()
        assertEquals(listOf<LanguagePickerEvent>(LanguagePickerEvent.UnexpectedErrorConsumed), events)
    }

    @Test
    @Config(qualifiers = "es-rES-w891dp-h411dp-land-hdpi")
    fun `en SHORT el titulo y la busqueda van en la misma fila`() {
        show()

        val title = compose.onNodeWithText(TITLE).getUnclippedBoundsInRoot()
        val search = compose.onNodeWithContentDescription(SEARCH).getUnclippedBoundsInRoot()

        assertTrue(title.right <= search.left)
        assertTrue(maxOf(title.top, search.top) < minOf(title.bottom, search.bottom))
        compose.onNodeWithText("Idioma 0").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "es-rES-w360dp-h400dp-hdpi", fontScale = 2f)
    fun `con poco alto y la fuente al 200 se llega al ultimo con scroll`() {
        show()

        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Idioma 57"))

        compose.onNodeWithText("Idioma 57").assertIsDisplayed()
    }

    private fun show() = compose.setContent { Screen() }

    @Composable
    private fun Screen() = AppTheme { ProvideAppLayout { LanguagePickerScreen(state, searchField, events::add) } }
}
