package com.translateme.alvaro.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.espresso.Espresso
import com.translateme.alvaro.IdleMainLooperRule
import com.translateme.alvaro.domain.language.ModelStatus
import com.translateme.alvaro.domain.vocabulary.newWord
import com.translateme.alvaro.ui.theme.AppTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.util.Locale

/** Del botón de idioma a Vocabulario, con los ViewModels de verdad y los repositorios en memoria. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-rES-w411dp-h891dp-mdpi")
class ChangeLanguageTest {
    @get:Rule(order = 0)
    val idleMainLooper = IdleMainLooperRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val vocabulary = Vocabulary()

    @Before
    fun setUp() {
        runBlocking {
            repeat(30) { add("de$it", "de", "Wort $it", it) }
            repeat(30) { add("fr$it", "fr", "mot $it", it) }
        }
        vocabulary.languages.wordCounts.value = mapOf("guest" to mapOf("de" to 30, "fr" to 30))
        compose.setContent {
            AppTheme {
                val backStacks = rememberMainBackStacks()
                val userMessages = vocabulary.userMessages
                MainNavigation(
                    userMessages,
                    backStacks,
                    onVocabularyLeft = { runBlocking { vocabulary.confirmDeletions() } },
                    entryProvider = { key, snackbarHostState ->
                        mainEntry(
                            key,
                            snackbarHostState,
                            backStacks,
                            userMessages,
                            onVocabularyEmptyChange = {},
                            vocabularyViewModel = { vocabulary.list },
                            wordFormViewModel = { wordId -> viewModel { vocabulary.form(wordId, createSavedStateHandle()) } },
                            languagePickerViewModel = { viewModel { vocabulary.languagePicker() } },
                        )
                    },
                )
            }
        }
    }

    @Test
    fun `tocar uno de Tus idiomas vuelve a Vocabulario con sus palabras, desde la primera`() {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Wort 0, palabra, Nueva"))
        openPicker()
        compose.onNodeWithText("Tus idiomas").assertIsDisplayed()

        choose("Francés")

        compose.onNodeWithText("Tus idiomas").assertDoesNotExist()
        compose.onNodeWithText("Francés").assertIsDisplayed()
        compose.onNodeWithText("30 palabras").assertIsDisplayed()
        compose.onNodeWithText("mot 29, palabra, Nueva").assertIsDisplayed()
    }

    @Test
    fun `tocar uno nuevo vuelve a Vocabulario vacio, y ya es uno de los mios`() {
        openPicker()

        choose("Afrikáans")

        compose.onNodeWithText("Aún no tienes palabras en Afrikáans").assertIsDisplayed()
        compose.onNodeWithText("Afrikáans").performClick()
        compose.waitForIdle()
        compose.onNode(hasText("Afrikáans") and hasText("0 palabras")).assertIsDisplayed()
    }

    @Test
    fun `C5 al elegir uno que no esta descargado, Vocabulario avisa de la descarga y el boton la indica`() {
        vocabulary.models.downloaded = setOf("en", "de", "es")
        vocabulary.models.statuses.value = mapOf(("af" to "es") to ModelStatus.DOWNLOADING)
        openPicker()

        choose("Afrikáans")

        compose.onNodeWithText("Descargando Afrikáans para usarlo sin conexión (unos 30 MB)").assertIsDisplayed()
        compose.onNode(hasText("Afrikáans") and hasStateDescription("Descargando…")).assertIsDisplayed()
    }

    @Test
    fun `volver sin elegir deja el idioma que habia, con la flecha y con atras`() {
        listOf({ compose.onNodeWithContentDescription("Atrás").performClick() }, { Espresso.pressBack() }).forEach { goBack ->
            openPicker()
            compose.onNodeWithText("Práctica").assertDoesNotExist()

            goBack()
            compose.waitForIdle()

            compose.onNodeWithText("Alemán").assertIsDisplayed()
            compose.onNodeWithText("Wort 29, palabra, Nueva").assertIsDisplayed()
        }
    }

    @Test
    fun `abrir la seleccion hace definitivo lo borrado y quita su aviso`() {
        compose.onNodeWithText("Wort 29, palabra, Nueva").performTouchInput { swipeLeft() }
        compose.waitForIdle()
        compose.onNodeWithText("Palabra borrada").assertIsDisplayed()

        openPicker()

        compose.onNodeWithText("Palabra borrada").assertDoesNotExist()
        assertEquals(0, runBlocking { vocabulary.pendingDeletions() })
    }

    @Test
    @Config(qualifiers = "es-rES-w1280dp-h800dp-land-mdpi")
    fun `con dos paneles, el formulario abierto se cierra al cambiar de idioma`() {
        compose.onNodeWithText("Wort 29, palabra, Nueva").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Editar palabra").assertIsDisplayed()

        openPicker()
        choose("Francés")

        compose.onNodeWithText("Editar palabra").assertDoesNotExist()
        compose.onNodeWithText("mot 29, palabra, Nueva").assertIsDisplayed()
    }

    @Test
    fun `al abrir la seleccion, Vocabulario no se mueve y la barra se queda debajo hasta que la tapa`() = assertPickerCoversNavigation()

    @Test
    @Config(qualifiers = "es-rES-w891dp-h411dp-land-mdpi")
    fun `al abrir la seleccion, Vocabulario no se mueve y el rail se queda debajo hasta que lo tapa`() = assertPickerCoversNavigation()

    @Test
    fun `al volver, Vocabulario ya esta en su sitio y la barra debajo de la seleccion`() {
        val add = addButtonBounds()
        openPicker()

        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("Atrás").performClick()
        advanceToHalfTransition()

        assertPickerFillsWindow()
        compose.onNodeWithText("Práctica").assertExists()
        assertEquals(add, addButtonBounds())
    }

    @Test
    fun `mientras se abre la seleccion, la barra no cambia de destino`() {
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Alemán").performClick()
        advanceToHalfTransition()

        compose.onNodeWithText("Práctica").performSemanticsAction(SemanticsActions.OnClick)
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()

        compose.onNodeWithText("Tus idiomas").assertIsDisplayed()
    }

    private fun assertPickerCoversNavigation() {
        val add = addButtonBounds()
        val navigation = compose.onNodeWithText("Práctica").getUnclippedBoundsInRoot()

        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Alemán").performClick()
        advanceToHalfTransition()

        assertEquals(add, addButtonBounds())
        assertEquals(navigation, compose.onNodeWithText("Práctica").getUnclippedBoundsInRoot())
        assertPickerFillsWindow()

        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithText("Práctica").assertDoesNotExist()
    }

    private fun assertPickerFillsWindow() {
        val picker = compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Idioma"))
        assertEquals(compose.onRoot().getUnclippedBoundsInRoot(), picker.getUnclippedBoundsInRoot())
    }

    private fun addButtonBounds() = compose.onNodeWithText("Añadir").getUnclippedBoundsInRoot()

    /** La transición entre pantallas dura 700 ms. */
    private fun advanceToHalfTransition() = compose.mainClock.advanceTimeBy(350)

    private fun openPicker() = choose("Alemán")

    private fun choose(language: String) {
        compose.onNodeWithText(language).performClick()
        compose.waitForIdle()
    }

    private suspend fun add(
        id: String,
        languageCode: String,
        term: String,
        second: Int,
    ) = vocabulary.add(
        newWord(id, languageCode, term, "palabra", null, Locale.forLanguageTag("es"), Instant.EPOCH.plusSeconds(second.toLong())),
    )
}
