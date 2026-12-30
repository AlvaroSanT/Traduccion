package com.translateme.alvaro.feature.language

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.domain.language.ModelStatus
import com.translateme.alvaro.ui.components.LanguageUi
import com.translateme.alvaro.ui.components.ProvideAppLayout
import com.translateme.alvaro.ui.theme.AppTheme
import kotlinx.collections.immutable.persistentListOf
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
    private var backClicks = 0
    private val manyLanguages = List(58) { LanguageUi("code$it", "Idioma $it") }.toImmutableList()
    private var state by mutableStateOf(LanguagePickerUiState(isFirstTime = true, allLanguages = manyLanguages))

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
        state = LanguagePickerUiState(isFirstTime = true, hasNoResults = true)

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

    @Test
    fun `al cambiar se ven Tus idiomas, con sus palabras y el activo marcado, y despues los demas`() {
        state = changing
        show()

        compose.onNode(hasText("Idioma") and isHeading()).assertIsDisplayed()
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Idioma")).assertExists()
        compose.onNodeWithText(TITLE).assertDoesNotExist()
        val mine = compose.onNode(hasText("Tus idiomas") and isHeading()).assertIsDisplayed().getUnclippedBoundsInRoot()
        val all = compose.onNode(hasText("Todos los idiomas") and isHeading()).assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(mine.bottom < all.top)
        // Un solo elemento para TalkBack: nombre, palabras y si es el activo.
        compose.onNode(hasText("Alemán") and hasText("1 palabra")).assertIsSelected().assertHeightIsAtLeast(56.dp)
        compose.onNode(hasText("Árabe") and hasText("0 palabras")).assertIsDisplayed()
        compose.onNode(isSelected()).assert(hasText("Alemán"))
    }

    @Test
    fun `al cambiar se puede tocar un idioma de cada seccion`() {
        state = changing
        show()

        listOf("Alemán", "Árabe", "Idioma 0").forEach { compose.onNodeWithText(it).performClick() }

        assertEquals(listOf("de", "ar", "code0").map { LanguagePickerEvent.LanguageSelected(it) }, events)
    }

    @Test
    fun `la flecha vuelve sin elegir nada, y mide 48 dp`() {
        state = changing
        show()

        compose
            .onNodeWithContentDescription("Atrás")
            .assertTouchHeightIsEqualTo(48.dp)
            .assertTouchWidthIsEqualTo(48.dp)
            .performClick()

        assertEquals(1, backClicks)
        assertEquals(emptyList<LanguagePickerEvent>(), events)
    }

    @Test
    fun `una seccion sin coincidencias no se ve`() {
        state = changing.copy(allLanguages = persistentListOf())
        show()
        compose.onNodeWithText("Tus idiomas").assertIsDisplayed()
        compose.onNodeWithText("Todos los idiomas").assertDoesNotExist()

        state = changing.copy(myLanguages = persistentListOf())
        compose.onNodeWithText("Tus idiomas").assertDoesNotExist()
        compose.onNodeWithText("Todos los idiomas").assertIsDisplayed()
    }

    @Test
    fun `al cambiar el titulo se va con el scroll y la busqueda no`() {
        state = changing
        show()

        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Idioma 57"))

        compose.onNodeWithText("Idioma").assertIsNotDisplayed()
        compose.onNodeWithContentDescription(SEARCH).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "es-rES-w891dp-h411dp-land-hdpi")
    fun `al cambiar en SHORT la flecha, el titulo y la busqueda van en la misma fila`() {
        state = changing
        show()

        val back = compose.onNodeWithContentDescription("Atrás").getUnclippedBoundsInRoot()
        val title = compose.onNodeWithText("Idioma").getUnclippedBoundsInRoot()
        val search = compose.onNodeWithContentDescription(SEARCH).getUnclippedBoundsInRoot()

        assertTrue(back.right <= title.left && title.right <= search.left)
        assertTrue(maxOf(back.top, title.top, search.top) < minOf(back.bottom, title.bottom, search.bottom))
        compose.onNodeWithText("Alemán").assertIsDisplayed()
    }

    @Test
    fun `cada fila dice como va su descarga, y si ya esta no dice nada`() {
        showWithStatuses(ModelStatus.DOWNLOADING, ModelStatus.WAITING_FOR_CONNECTION, ModelStatus.READY)

        compose.onNode(hasText("Idioma A") and hasText("Descargando…")).assertIsDisplayed()
        compose.onNode(hasText("Idioma B") and hasText("Se descargará cuando haya conexión")).assertIsDisplayed()
        compose.onNodeWithText("Idioma C").assertTextEquals("Idioma C", "3 palabras")
        compose.onNodeWithText("Reintentar").assertDoesNotExist()
    }

    @Test
    fun `una descarga fallida lo dice y se puede reintentar sin elegir el idioma`() {
        showWithStatuses(ModelStatus.FAILED)

        compose.onNode(hasText("Idioma A") and hasText("No se ha podido descargar")).assertIsDisplayed()
        compose.onNodeWithText("Reintentar").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(listOf<LanguagePickerEvent>(LanguagePickerEvent.RetryDownloadClicked("A")), events)

        events.clear()
        compose.onNodeWithText("Idioma A").performTouchInput { click(centerLeft) }
        assertEquals(listOf<LanguagePickerEvent>(LanguagePickerEvent.LanguageSelected("A")), events)
    }

    private fun showWithStatuses(vararg statuses: ModelStatus) {
        val mine =
            statuses.mapIndexed { index, status ->
                val code = "${'A' + index}"
                StudyLanguageUi(LanguageUi(code, "Idioma $code"), wordCount = 3, isActive = index == 0, modelStatus = status)
            }
        state = changing.copy(myLanguages = mine.toImmutableList())
        show()
    }

    private val changing =
        LanguagePickerUiState(
            isFirstTime = false,
            myLanguages =
                persistentListOf(
                    StudyLanguageUi(LanguageUi("de", "Alemán"), wordCount = 1, isActive = true),
                    StudyLanguageUi(LanguageUi("ar", "Árabe"), wordCount = 0, isActive = false),
                ),
            allLanguages = manyLanguages,
        )

    private fun show() = compose.setContent { Screen() }

    @Composable
    private fun Screen() =
        AppTheme {
            ProvideAppLayout { LanguagePickerScreen(state, searchField, events::add, onBackClick = { backClicks++ }) }
        }
}
