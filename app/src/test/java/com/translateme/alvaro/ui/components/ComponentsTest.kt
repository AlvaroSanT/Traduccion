package com.translateme.alvaro.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.R
import com.translateme.alvaro.domain.srs.MasteryLevel
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import com.translateme.alvaro.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Comportamiento, TalkBack y medidas de los componentes compartidos. Su aspecto lo comparan las capturas. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "+es-rES")
class ComponentsTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<String>()

    @Test
    fun `los botones miden 52 dp y avisan al tocarlos`() {
        val names = listOf("Principal", "Secundario", "Texto", "Google", "Invitado")
        show {
            PrimaryButton("Principal", onClick = { events += "Principal" })
            SecondaryButton("Secundario", onClick = { events += "Secundario" })
            AppTextButton("Texto", onClick = { events += "Texto" })
            PrimaryGameButton("Google", onClick = { events += "Google" })
            SecondaryGameButton("Invitado", onClick = { events += "Invitado" })
        }

        names.forEach { compose.onNodeWithText(it).assertHeightIsEqualTo(52.dp).performClick() }

        assertEquals(names, events)
    }

    @Test
    fun `un boton desactivado no avisa`() {
        show {
            PrimaryButton("Principal", onClick = { events += "Principal" }, enabled = false)
            SecondaryButton("Secundario", onClick = { events += "Secundario" }, enabled = false)
            AppTextButton("Texto", onClick = { events += "Texto" }, enabled = false)
        }

        listOf("Principal", "Secundario", "Texto").forEach {
            compose.onNodeWithText(it).assertIsNotEnabled().performClick()
        }

        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun `el chip de estado dice el nombre de cada nivel`() {
        show { MasteryLevel.entries.forEach { MasteryChip(it) } }

        listOf("Nueva", "Aprendiendo", "En repaso", "Dominada").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
    }

    @Test
    fun `los chips dicen si estan marcados, avisan y se tocan en 48 dp`() {
        show {
            MasteryFilterChip(MasteryLevel.NEW, selected = true, onClick = { events += "Nueva" })
            MasteryFilterChip(MasteryLevel.REVIEW, selected = false, onClick = { events += "En repaso" })
            PartOfSpeechChip(PartOfSpeech.NOUN, selected = true, onClick = { events += "Sustantivo" })
            PartOfSpeechChip(PartOfSpeech.VERB, selected = false, onClick = { events += "Verbo" })
        }

        listOf("Nueva", "Sustantivo").forEach { compose.onNodeWithText(it).assertIsSelected() }
        listOf("En repaso", "Verbo").forEach { compose.onNodeWithText(it).assertIsNotSelected() }
        val names = listOf("Nueva", "En repaso", "Sustantivo", "Verbo")
        names.forEach { compose.onNodeWithText(it).assertTouchHeightIsEqualTo(48.dp).performClick() }
        assertEquals(names, events)
    }

    @Test
    fun `los tipos de palabra tienen nombre`() {
        show { PartOfSpeech.entries.forEach { PartOfSpeechChip(it, selected = false, onClick = {}) } }

        listOf("Sustantivo", "Verbo", "Adjetivo", "Adverbio", "Otro").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
    }

    @Test
    fun `la tarjeta de palabra ensena sus datos y mide 68 dp como minimo`() {
        show {
            WordCard(
                "Umweg",
                "rodeo",
                PartOfSpeech.NOUN,
                MasteryLevel.REVIEW,
                languageCode = "de",
                onClick = {},
                Modifier.testTag("card"),
            )
        }

        compose.onNodeWithTag("card").assertHeightIsAtLeast(68.dp).assertIsDisplayed()
    }

    @Test
    fun `TalkBack lee la tarjeta como un solo elemento, con el termino en el idioma de estudio`() {
        show { WordCard("Umweg", "rodeo", PartOfSpeech.NOUN, MasteryLevel.REVIEW, languageCode = "de", onClick = {}) }

        val node = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).assertCountEquals(1)[0]
        val text = node.fetchSemanticsNode().config[SemanticsProperties.Text].single()

        assertEquals("Umweg, rodeo, Sustantivo, En repaso", text.text)
        val span = text.spanStyles.single { it.item.localeList != null }
        assertEquals(LocaleList("de"), span.item.localeList)
        assertEquals("Umweg", text.text.substring(span.start, span.end))
    }

    @Test
    fun `la tarjeta es un boton que avisa al tocarla, y dice si esta seleccionada`() {
        show {
            WordCard("Umweg", "rodeo", null, MasteryLevel.NEW, languageCode = "de", onClick = { events += "Umweg" }, isSelected = true)
            WordCard("doch", "sí", null, MasteryLevel.NEW, languageCode = "de", onClick = { events += "doch" })
        }

        val selected = compose.onNodeWithText("Umweg, rodeo, Nueva").assertIsSelected()
        // Sin seleccionar no dice nada: en el móvil nunca hay ninguna seleccionada.
        val other = compose.onNodeWithText("doch, sí, Nueva").assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Selected))
        listOf(selected, other).forEach {
            it.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)).performClick()
        }

        assertEquals(listOf("Umweg", "doch"), events)
    }

    @Test
    fun `una palabra sin tipo no lo menciona`() {
        show { WordCard("Umweg", "rodeo", partOfSpeech = null, MasteryLevel.NEW, languageCode = "de", onClick = {}) }

        compose.onNodeWithText("Umweg, rodeo, Nueva").assertIsDisplayed()
    }

    @Test
    fun `el boton de idioma dice cual esta activo, avisa y mide 48 dp como minimo`() {
        show { LanguageButton(LanguageUi("de", "Alemán"), onClick = { events += "Alemán" }) }

        compose
            .onNodeWithText("Alemán")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertEquals(listOf("Alemán"), events)
    }

    @Test
    fun `el boton de idioma indica que se esta descargando, sin porcentaje, y se puede tocar`() {
        var isDownloading by mutableStateOf(true)
        show { LanguageButton(LanguageUi("de", "Alemán"), onClick = { events += "Alemán" }, isDownloading = isDownloading) }

        val downloading = hasText("Alemán") and hasStateDescription("Descargando…")
        compose.onNode(downloading).performClick()
        assertEquals(listOf("Alemán"), events)

        // El indicador no es otro elemento más para TalkBack: el botón ya lo dice.
        compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertDoesNotExist()

        isDownloading = false
        compose.onNode(downloading).assertDoesNotExist()
    }

    @Test
    fun `el campo lleva su etiqueta y escribe en su estado`() {
        val state = TextFieldState()
        show { AppTextField(state, label = "Término") }

        compose.onNodeWithText("Término").assert(hasSetTextAction()).performTextInput("Umweg")

        assertEquals("Umweg", state.text.toString())
    }

    @Test
    fun `el campo anuncia su error y lo ensena`() {
        show { AppTextField(TextFieldState("Umweg"), label = "Término", errorMessage = "Máximo 30 caracteres") }

        compose
            .onNodeWithText("Término")
            .assertHeightIsAtLeast(52.dp)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Error, "Máximo 30 caracteres"))
        compose.onNodeWithText("Máximo 30 caracteres", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `la busqueda solo ensena el boton de borrar con texto, y la vacia`() {
        val state = TextFieldState()
        show { SearchField(state, label = "Buscar idioma") }
        compose.onAllNodesWithContentDescription("Borrar búsqueda").assertCountEquals(0)

        compose.onNodeWithContentDescription("Buscar idioma").performTextInput("ale")
        compose
            .onNodeWithContentDescription("Borrar búsqueda")
            .assertTouchWidthIsEqualTo(48.dp)
            .assertTouchHeightIsEqualTo(48.dp)
            .performClick()

        assertEquals("", state.text.toString())
        compose.onAllNodesWithContentDescription("Borrar búsqueda").assertCountEquals(0)
    }

    @Test
    fun `el estado vacio ensena su accion y avisa al tocarla`() {
        show {
            EmptyState(R.drawable.ic_search, text = "Ninguna palabra coincide", actionText = "Quitar filtros", onActionClick = {
                events +=
                    "Quitar"
            })
        }

        compose.onNodeWithText("Ninguna palabra coincide").assertIsDisplayed()
        compose.onNodeWithText("Quitar filtros").performClick()

        assertEquals(listOf("Quitar"), events)
    }

    @Test
    fun `la carga se anuncia y admite un texto`() {
        compose.mainClock.autoAdvance = false
        show { FullScreenLoading(text = "Preparando tu cuenta") }

        compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()
        compose.onNodeWithText("Preparando tu cuenta").assertIsDisplayed()
    }

    @Test
    fun `el error se puede reintentar`() {
        show { FullScreenError(message = "No se ha podido descargar", onRetryClick = { events += "Reintentar" }) }

        compose.onNodeWithText("No se ha podido descargar").assertIsDisplayed()
        compose.onNodeWithText("Reintentar").performClick()

        assertEquals(listOf("Reintentar"), events)
    }

    @Test
    fun `el dialogo apila las acciones en orden, a todo el ancho, y cada una avisa`() {
        val names = listOf("Vincular", "Cerrar sesión y borrar", "Cancelar")
        show {
            ConfirmDialog(
                title = "Perderás todo tu vocabulario",
                text = "No podrás recuperarlo.",
                actions = names.mapIndexed { index, name -> DialogAction(name, isDestructive = index == 1) { events += name } },
                onDismissRequest = { events += "Cerrado" },
            )
        }

        compose.onNodeWithText("Perderás todo tu vocabulario").assert(isHeading()).assertIsDisplayed()
        compose.onNodeWithText("No podrás recuperarlo.").assertIsDisplayed()
        val bounds = names.map { compose.onNodeWithText(it).getUnclippedBoundsInRoot() }
        bounds.zipWithNext { above, below ->
            assertTrue(above.bottom <= below.top)
            assertEquals(above.left, below.left)
            assertEquals(above.right, below.right)
        }
        // 360 dp de máximo menos el relleno de 24 dp por lado.
        assertTrue(bounds.first().right - bounds.first().left <= 312.dp)
        names.forEach { compose.onNodeWithText(it).performClick() }
        assertEquals(names, events)
    }

    private fun isHeading() = SemanticsMatcher("es un título") { it.config.getOrNull(SemanticsProperties.Heading) != null }

    private fun show(content: @Composable () -> Unit) = compose.setContent { AppTheme { Column { content() } } }
}
