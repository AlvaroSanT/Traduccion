package com.translateme.alvaro.feature.vocabulary

import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.domain.translation.TranslationCandidate
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import com.translateme.alvaro.ui.components.ProvideAppLayout
import com.translateme.alvaro.ui.theme.AppTheme
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val TOO_LONG = "Máximo 30 caracteres"
private val CANDIDATES =
    SuggestionsUi.Candidates(
        persistentListOf(TranslationCandidate("rodeo", PartOfSpeech.NOUN), TranslationCandidate("desvío", PartOfSpeech.NOUN)),
        selectedIndex = 0,
    )
private const val SHORT = "es-rES-w891dp-h411dp-land-hdpi"

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-rES-w411dp-h891dp-hdpi")
class WordFormScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val termField = TextFieldState()
    private val translationField = TextFieldState()
    private val events = mutableListOf<WordFormEvent>()
    private var state by mutableStateOf(WordFormUiState())
    private var height by mutableStateOf(Dp.Unspecified)
    private lateinit var view: View

    @Test
    fun `se abre con el foco en el termino, los campos, los tipos y Guardar desactivado`() {
        show()

        compose.onNodeWithText("Nueva palabra").assertIsDisplayed().assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
        field("Término").assertIsDisplayed().assertIsFocused()
        field("Traducción").assertIsDisplayed()
        compose.onNodeWithText("Tipo (opcional)").assertIsDisplayed()
        listOf("Sustantivo", "Verbo", "Adjetivo", "Adverbio", "Otro").forEach {
            compose.onNodeWithText(it).assertIsDisplayed().assertIsNotSelected()
        }
        compose.onNodeWithText("Guardar").assertIsDisplayed().assertIsNotEnabled()
    }

    @Test
    fun `no deja hueco para las traducciones`() {
        show()

        val translation = field("Traducción").getUnclippedBoundsInRoot()
        val type = compose.onNodeWithText("Tipo (opcional)").getUnclippedBoundsInRoot()
        assertEquals(12f, (type.top - translation.bottom).value, 1f)
    }

    @Test
    fun `siguiente en el teclado pasa del termino a la traduccion`() {
        show()

        field("Término").performImeAction()

        field("Traducción").assertIsFocused()
    }

    @Test
    fun `Hecho en el termino traduce ya, pero al editar el teclado sigue diciendo Siguiente`() {
        show()
        field("Término").assert(SemanticsMatcher.expectValue(SemanticsProperties.ImeAction, ImeAction.Done)).performImeAction()
        assertEquals(listOf<WordFormEvent>(WordFormEvent.TermImeDone), events)

        state = WordFormUiState(isEditing = true)
        field("Término").assert(SemanticsMatcher.expectValue(SemanticsProperties.ImeAction, ImeAction.Next)).performImeAction()
        assertEquals(1, events.size)
    }

    @Test
    fun `mientras traduce hay una barra de progreso entre la traduccion y el tipo, y al vaciar se repliega`() {
        state = WordFormUiState(suggestions = SuggestionsUi.Loading)
        show()

        val bar = compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed().getUnclippedBoundsInRoot()
        val text = compose.onNodeWithText("Traduciendo…").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(bar.top >= field("Traducción").getUnclippedBoundsInRoot().bottom)
        assertTrue(text.bottom <= compose.onNodeWithText("Tipo (opcional)").getUnclippedBoundsInRoot().top)

        state = WordFormUiState()
        compose.onNodeWithText("Traduciendo…").assertDoesNotExist()
        val gap =
            compose.onNodeWithText("Tipo (opcional)").getUnclippedBoundsInRoot().top - field("Traducción").getUnclippedBoundsInRoot().bottom
        assertEquals(12f, gap.value, 1f)
    }

    @Test
    fun `la zona de sugerencias se abre con una animacion de 250 ms`() {
        show()
        compose.waitForIdle()
        val closed = typeTop()
        compose.mainClock.autoAdvance = false

        state = WordFormUiState(suggestions = SuggestionsUi.Loading)
        val tops =
            List(30) {
                compose.mainClock.advanceTimeByFrame()
                typeTop()
            }

        // Fotogramas de 16 ms. Se deja margen para los que tarda en empezar.
        val frames = tops.count { closed < it && it < tops.last() }
        assertTrue("$closed $tops", frames in 11..16)
    }

    @Test
    fun `las candidatas no enseñan el tipo, la elegida va marcada, y tocar otra avisa`() {
        state = WordFormUiState(partOfSpeech = PartOfSpeech.NOUN, suggestions = CANDIDATES)
        show()

        compose
            .onNodeWithText("rodeo")
            .assertIsDisplayed()
            .assertIsSelected()
            .assertTouchHeightIsEqualTo(48.dp)
        compose.onNodeWithText("Sustantivo").assertIsSelected()
        compose.onAllNodesWithText("Sustantivo", substring = true).assertCountEquals(1)
        compose.onNodeWithText("desvío").assertIsNotSelected().performClick()

        assertEquals(listOf<WordFormEvent>(WordFormEvent.CandidateSelected(1)), events)
    }

    @Test
    fun `TalkBack lee cuantas traducciones hay o que no hay ninguna`() {
        state = WordFormUiState(suggestions = CANDIDATES)
        show()
        val isLive = SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)
        compose.onNodeWithContentDescription("2 traducciones").assert(isLive)

        state = WordFormUiState(suggestions = SuggestionsUi.NotFound)
        compose.onNodeWithText("No hemos encontrado ninguna traducción").assertIsDisplayed().assert(isLive)
    }

    @Test
    fun `solo la traduccion sin conexion lleva su etiqueta, encima de la candidata, y TalkBack la lee`() {
        state = WordFormUiState(suggestions = CANDIDATES)
        show()
        compose.onNodeWithText("Traducción sin conexión").assertDoesNotExist()

        state = WordFormUiState(suggestions = CANDIDATES.copy(isOffline = true))
        val label = compose.onNodeWithText("Traducción sin conexión").assertIsDisplayed()
        label.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
        val candidate = compose.onNodeWithText("rodeo").assertIsDisplayed().assertIsSelected()
        assertTrue(label.getUnclippedBoundsInRoot().bottom <= candidate.getUnclippedBoundsInRoot().top)
    }

    @Test
    fun `si no se puede traducir lo dice debajo de la traduccion, y TalkBack lo lee`() {
        show()

        mapOf(
            SuggestionsUi.ManualOnly to "Sin conexión y con el idioma aún sin descargar: escribe la traducción tú.",
            SuggestionsUi.Error to "Algo ha fallado. Inténtalo de nuevo.",
        ).forEach { (suggestions, text) ->
            state = WordFormUiState(suggestions = suggestions)
            val message = compose.onNodeWithText(text).assertIsDisplayed()
            message.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
            assertTrue(message.getUnclippedBoundsInRoot().top >= field("Traducción").getUnclippedBoundsInRoot().bottom)
        }
        compose.onNodeWithText("conexión", substring = true).assertDoesNotExist()
    }

    @Test
    fun `el teclado empieza en mayuscula en los dos campos, sin tocar lo escrito`() {
        show()

        listOf("Término" to termField, "Traducción" to translationField).forEach { (label, text) ->
            field(label).performClick()
            assertEquals(label, InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, capitalization())

            field(label).performTextInput("umweg")
            assertEquals("umweg", text.text.toString())
        }
    }

    @Test
    fun `un texto largo no se recorta y el error va en su campo`() {
        val text = "a".repeat(40)
        show()

        field("Término").performTextInput(text)
        state = WordFormUiState(termError = FieldError.TOO_LONG)

        assertEquals(text, termField.text.toString())
        compose.onNodeWithText(TOO_LONG, useUnmergedTree = true).assertIsDisplayed()
        field("Término").assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, TOO_LONG))
        field("Traducción").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))

        state = WordFormUiState(translationError = FieldError.TOO_LONG)
        field("Término").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Error))
        field("Traducción").assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, TOO_LONG))
    }

    @Test
    fun `tocar un tipo avisa, tambien si ya esta marcado`() {
        state = WordFormUiState(partOfSpeech = PartOfSpeech.NOUN)
        show()

        compose.onNodeWithText("Sustantivo").assertIsSelected().performClick()
        compose.onNodeWithText("Verbo").assertIsNotSelected().performClick()

        val expected = listOf(PartOfSpeech.NOUN, PartOfSpeech.VERB).map { WordFormEvent.PartOfSpeechToggled(it) }
        assertEquals(expected, events)
    }

    @Test
    fun `Guardar y la X avisan al tocarlos`() {
        state = WordFormUiState(canSave = true)
        show()

        compose.onNodeWithText("Guardar").assertIsEnabled().performClick()
        compose.onNodeWithContentDescription("Cerrar").performClick()

        assertEquals(listOf(WordFormEvent.SaveClicked, WordFormEvent.CloseRequested), events)
    }

    @Test
    fun `las areas tactiles llegan a 48 dp`() {
        show()

        compose.onNodeWithContentDescription("Cerrar").assertTouchWidthIsEqualTo(48.dp).assertTouchHeightIsEqualTo(48.dp)
        compose.onNodeWithText("Otro").assertTouchHeightIsEqualTo(48.dp)
        compose.onNodeWithText("Guardar").assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun `si no se ha podido guardar lo dice encima de Guardar`() {
        state = WordFormUiState(canSave = true, saveFailed = true)
        show()

        val error = compose.onNodeWithText("Algo ha fallado. Inténtalo de nuevo.").assertIsDisplayed()
        error.assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion))
        assertTrue(error.getUnclippedBoundsInRoot().bottom <= compose.onNodeWithText("Guardar").getUnclippedBoundsInRoot().top)
    }

    @Test
    fun `el aviso de duplicado dice cual es y deja abrirla o cancelar`() {
        state = WordFormUiState(canSave = true, dialog = WordFormDialog.Duplicate("1", "Umweg", "rodeo"))
        show()

        compose.onNodeWithText("Ya tienes esta palabra").assertIsDisplayed()
        compose.onNodeWithText("«Umweg» → «rodeo»").assertIsDisplayed()
        compose.onNodeWithText("Editar").assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText("Cancelar").assertHeightIsAtLeast(48.dp).performClick()

        assertEquals(listOf(WordFormEvent.OpenDuplicateClicked, WordFormEvent.DialogDismissed), events)
    }

    @Test
    fun `antes de descartar pregunta segun sea nueva o no, con la accion segura arriba`() {
        state = WordFormUiState(dialog = WordFormDialog.DiscardChanges)
        show()
        compose.onNodeWithText("¿Descartar la palabra?").assertIsDisplayed()

        state = WordFormUiState(isEditing = true, dialog = WordFormDialog.DiscardChanges)
        compose.onNodeWithText("¿Descartar los cambios?").assertIsDisplayed()

        val keep = compose.onNodeWithText("Seguir editando").assertHeightIsAtLeast(48.dp).performClick()
        val discard = compose.onNodeWithText("Descartar").assertHeightIsAtLeast(48.dp).performClick()
        assertTrue(keep.getUnclippedBoundsInRoot().bottom <= discard.getUnclippedBoundsInRoot().top)
        assertEquals(listOf(WordFormEvent.DialogDismissed, WordFormEvent.DiscardConfirmed), events)
    }

    @Test
    fun `al editar lo dice el titulo, y el teclado no se abre solo`() {
        state = WordFormUiState(isEditing = true)
        show()

        compose.onNodeWithText("Editar palabra").assertIsDisplayed()
        compose.onNodeWithText("Nueva palabra").assertDoesNotExist()
        field("Término").assertIsNotFocused()
    }

    @Test
    fun `Borrar solo esta al editar, y avisa al tocarlo`() {
        show()
        compose.onNodeWithContentDescription("Borrar").assertDoesNotExist()

        state = WordFormUiState(isEditing = true)
        compose
            .onNodeWithContentDescription("Borrar")
            .assertTouchWidthIsEqualTo(48.dp)
            .assertTouchHeightIsEqualTo(48.dp)
            .performClick()

        assertEquals(listOf<WordFormEvent>(WordFormEvent.DeleteClicked), events)
    }

    @Test
    fun `con poco alto, Guardar sigue a la vista y a lo demas se llega con scroll`() {
        height = 300.dp
        show()

        compose.onNodeWithText("Guardar").assertIsDisplayed()
        assertTrue(compose.onNodeWithText("Guardar").getUnclippedBoundsInRoot().bottom <= 300.dp)
        compose.onNodeWithText("Otro").performScrollTo().assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = SHORT)
    fun `en SHORT el tipo y Guardar van a la derecha de los campos`() {
        show()

        val fields = field("Término").getUnclippedBoundsInRoot()
        listOf("Tipo (opcional)", "Guardar").forEach {
            assertTrue(it, compose.onNodeWithText(it).getUnclippedBoundsInRoot().left >= fields.right)
        }
        assertTrue(field("Traducción").getUnclippedBoundsInRoot().top >= fields.bottom)
    }

    private fun typeTop() = compose.onNodeWithText("Tipo (opcional)").getUnclippedBoundsInRoot().top

    private fun field(label: String) = compose.onNode(hasSetTextAction() and hasText(label)).assertTextContains(label)

    /** Lo que el campo con el foco le pide al teclado. */
    private fun capitalization(): Int {
        val info = EditorInfo()
        compose.runOnIdle { view.onCreateInputConnection(info) }
        val flags = InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_CAP_WORDS or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
        return info.inputType and flags
    }

    private fun show() =
        compose.setContent {
            view = LocalView.current
            AppTheme {
                ProvideAppLayout {
                    Box(Modifier.height(height)) { WordFormContent(state, termField, translationField, events::add) }
                }
            }
        }
}
