package com.translateme.alvaro.app

import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.translateme.alvaro.IdleMainLooperRule
import com.translateme.alvaro.domain.vocabulary.newWord
import com.translateme.alvaro.ui.theme.AppTheme
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.time.Instant
import java.util.Locale

private const val TABLET = "es-rES-w1280dp-h800dp-land-mdpi"
private const val UMWEG = "Umweg, rodeo, Nueva"
private const val DOCH = "doch, sí, Nueva"
private const val DISCARD_WORD = "¿Descartar la palabra?"
private const val DISCARD_CHANGES = "¿Descartar los cambios?"
private const val EMPTY_DETAIL = "Selecciona una palabra o añade una nueva"

/** Salir del formulario de verdad, con cambios y sin ellos, desde todos los sitios por los que se puede. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-rES-w411dp-h891dp-mdpi")
class DiscardChangesTest {
    @get:Rule(order = 0)
    val idleMainLooper = IdleMainLooperRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val vocabulary = Vocabulary()

    @Before
    fun setUp() {
        runBlocking {
            listOf("Umweg" to "rodeo", "doch" to "sí").forEachIndexed { index, (term, translation) ->
                vocabulary.add(newWord("$index", "de", term, translation, null, Locale.forLanguageTag("es"), Instant.EPOCH))
            }
        }
        vocabulary.languages.wordCounts.value = mapOf("guest" to mapOf("de" to 2))
        compose.setContent {
            AppTheme {
                val backStacks = rememberMainBackStacks()
                val userMessages = remember { UserMessages() }
                MainNavigation(
                    userMessages,
                    backStacks,
                    entryProvider = { key, snackbarHostState ->
                        mainEntry(
                            key,
                            snackbarHostState,
                            backStacks,
                            userMessages,
                            onVocabularyEmptyChange = {},
                            vocabularyViewModel = { vocabulary.list },
                            wordFormViewModel = { wordId -> viewModel { vocabulary.form(wordId, createSavedStateHandle()) } },
                            practiceViewModel = { vocabulary.practice },
                            languagePickerViewModel = { viewModel { vocabulary.languagePicker() } },
                        )
                    },
                )
            }
        }
    }

    @Test
    fun `con cambios, la X, atras y deslizar el sheet preguntan y lo dejan abierto`() {
        tap("Añadir")
        field("Término").performTextInput("Haus")

        listOf(::tapClose, ::sheetBack, ::swipeSheetDown).forEach { close ->
            close()
            compose.onNodeWithText(DISCARD_WORD).assertIsDisplayed()

            tap("Seguir editando")
            compose.onNodeWithText(DISCARD_WORD).assertDoesNotExist()
            compose.onNodeWithText("Nueva palabra").assertIsDisplayed()
            field("Término").assertTextContains("Haus")
        }

        tapClose()
        tap("Descartar")
        compose.onNodeWithText("Nueva palabra").assertDoesNotExist()
        compose.onNodeWithText("2 palabras").assertIsDisplayed()
    }

    @Test
    fun `sin cambios, la X, atras y deslizar el sheet lo cierran sin preguntar`() {
        listOf(::tapClose, ::sheetBack, ::swipeSheetDown).forEach { close ->
            listOf("Añadir" to "Nueva palabra", UMWEG to "Editar palabra").forEach { (opener, title) ->
                tap(opener)
                compose.onNodeWithText(title).assertIsDisplayed()

                close()

                compose.onNodeWithText(title).assertDoesNotExist()
                compose.onNodeWithText("Seguir editando").assertDoesNotExist()
            }
        }
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `con dos paneles, atras tambien pregunta, y sin cambios cierra`() {
        editUmweg()
        back()
        compose.onNodeWithText(DISCARD_CHANGES).assertIsDisplayed()

        tap("Descartar")
        compose.onNodeWithText(EMPTY_DETAIL).assertIsDisplayed()

        tap(UMWEG)
        back()
        compose.onNodeWithText(EMPTY_DETAIL).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `con dos paneles y cambios, tocar otra palabra pregunta, y al descartar la abre`() {
        editUmweg()

        tap(DOCH)
        compose.onNodeWithText(DISCARD_CHANGES).assertIsDisplayed()
        tap("Seguir editando")
        field("Traducción").assertTextContains("desvío")
        compose.onNodeWithText(UMWEG).assertIsSelected()

        tap(DOCH)
        tap("Descartar")

        field("Término").assertTextContains("doch")
        compose.onNodeWithText(DOCH).assertIsSelected()
        compose.onNodeWithText(UMWEG).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `con dos paneles, tocar la palabra que ya esta abierta no pregunta ni pierde los cambios`() {
        editUmweg()

        tap(UMWEG)

        compose.onNodeWithText(DISCARD_CHANGES).assertDoesNotExist()
        field("Traducción").assertTextContains("desvío")
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `con dos paneles y cambios, Añadir pregunta, y al descartar abre una palabra vacia`() {
        editUmweg()
        tap("Añadir")
        compose.onNodeWithText(DISCARD_CHANGES).assertIsDisplayed()
        tap("Descartar")
        assertEmptyNewWord()

        // También si lo que se descarta es otra palabra nueva.
        field("Traducción").performTextInput("casa")
        compose.onNodeWithText("Verbo").performClick()
        tap("Añadir")
        compose.onNodeWithText(DISCARD_WORD).assertIsDisplayed()
        tap("Descartar")
        assertEmptyNewWord()
        field("Término").performTextInput("Haus")
        field("Traducción").performTextInput("casa")
        tap("Guardar")
        compose.onNodeWithText("Haus, casa, Nueva").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `con dos paneles y cambios, tocar otro destino pregunta, y al descartar va a el`() {
        editUmweg()

        tap("Práctica")
        compose.onNodeWithText(DISCARD_CHANGES).assertIsDisplayed()
        tap("Seguir editando")
        compose.onNodeWithText("Vocabulario").assertIsSelected()
        field("Traducción").assertTextContains("desvío")

        tap("Práctica")
        tap("Descartar")
        compose.onNodeWithText("Práctica").assertIsSelected()
        compose.onNodeWithText("Contrarreloj").assertIsDisplayed()

        tap("Vocabulario")
        compose.onNodeWithText(EMPTY_DETAIL).assertIsDisplayed()
        compose.onNodeWithText(UMWEG).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `con dos paneles y sin cambios, tocar otro destino cierra el formulario sin preguntar`() {
        tap(UMWEG)

        tap("Práctica")
        compose.onNodeWithText("Contrarreloj").assertIsDisplayed()

        tap("Vocabulario")
        compose.onNodeWithText(EMPTY_DETAIL).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `con dos paneles y cambios, el boton de idioma pregunta, y al descartar abre la seleccion`() {
        editUmweg()

        tap("Alemán")
        compose.onNodeWithText(DISCARD_CHANGES).assertIsDisplayed()
        tap("Seguir editando")
        compose.onNodeWithText("Tus idiomas").assertDoesNotExist()
        field("Traducción").assertTextContains("desvío")

        tap("Alemán")
        tap("Descartar")
        compose.onNodeWithText("Tus idiomas").assertIsDisplayed()

        compose.onNodeWithContentDescription("Atrás").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(EMPTY_DETAIL).assertIsDisplayed()
        compose.onNodeWithText(UMWEG).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `con dos paneles y sin cambios, el boton de idioma abre la seleccion sin preguntar`() {
        tap(UMWEG)

        tap("Alemán")
        compose.onNodeWithText("Tus idiomas").assertIsDisplayed()

        compose.onNodeWithContentDescription("Atrás").performClick()
        compose.waitForIdle()
        compose.onNodeWithText(EMPTY_DETAIL).assertIsDisplayed()
    }

    private fun assertEmptyNewWord() {
        compose.onNodeWithText("Nueva palabra").assertIsDisplayed()
        listOf("rodeo", "desvío", "casa").forEach { compose.onNode(hasSetTextAction() and hasText(it)).assertDoesNotExist() }
        field("Término").assertIsFocused()
        compose.onNodeWithText("Guardar").assertIsNotEnabled()
    }

    private fun editUmweg() {
        tap(UMWEG)
        field("Traducción").performTextReplacement("desvío")
    }

    private fun field(label: String) = compose.onNode(hasSetTextAction() and hasText(label))

    private fun tap(text: String) {
        compose.onNodeWithText(text).performClick()
        compose.waitForIdle()
    }

    private fun tapClose() {
        compose.onNodeWithContentDescription("Cerrar").performClick()
        compose.waitForIdle()
    }

    /** El último diálogo creado puede ser el de descartar, ya cerrado. */
    private fun sheetBack() {
        val sheet = ShadowDialog.getShownDialogs().last { it.isShowing } as ComponentDialog
        compose.runOnUiThread { sheet.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun swipeSheetDown() {
        val title = compose.onNode(hasText("Nueva palabra") or hasText("Editar palabra"))
        title.performTouchInput { swipeDown(startY = centerY, endY = centerY + 700) }
        compose.waitForIdle()
    }
}
