package com.translateme.alvaro.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.espresso.Espresso
import com.translateme.alvaro.IdleMainLooperRule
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

private const val SEARCH = "Buscar palabra"
private const val UBUNG = "Übung, práctica, Nueva"
private const val HAUS = "Haus, casa, Nueva"

/** Buscar en Vocabulario, con los ViewModels de verdad y los repositorios en memoria. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-rES-w411dp-h891dp-mdpi")
class SearchVocabularyTest {
    @get:Rule(order = 0)
    val idleMainLooper = IdleMainLooperRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val vocabulary = Vocabulary()
    private var list by mutableStateOf(vocabulary.list)

    @Before
    fun setUp() {
        runBlocking {
            listOf("Übung" to "práctica", "Haus" to "casa").forEach { (term, translation) ->
                vocabulary.add(newWord(term, "de", term, translation, null, Locale.forLanguageTag("es"), Instant.EPOCH))
            }
        }
        compose.setContent {
            AppTheme {
                val backStacks = rememberMainBackStacks()
                MainNavigation(
                    vocabulary.userMessages,
                    backStacks,
                    entryProvider = { key, snackbarHostState ->
                        mainEntry(
                            key,
                            snackbarHostState,
                            backStacks,
                            vocabulary.userMessages,
                            onVocabularyEmptyChange = {},
                            vocabularyViewModel = { list },
                            wordFormViewModel = { wordId -> viewModel { vocabulary.form(wordId, createSavedStateHandle()) } },
                            practiceViewModel = { vocabulary.practice },
                        )
                    },
                )
            }
        }
    }

    @Test
    fun `busca al escribir, por el termino o por la traduccion`() {
        listOf("ubu", "PRACT").forEach {
            search(it)

            compose.onNodeWithText(UBUNG).assertIsDisplayed()
            compose.onNodeWithText("1 palabra").assertIsDisplayed()
            compose.onNodeWithText(HAUS).assertDoesNotExist()
            back()
        }
    }

    @Test
    fun `atras cierra la busqueda y la vacia`() {
        search("ubu")

        back()

        listOf("Alemán", UBUNG, HAUS).forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithContentDescription("Buscar").performClick()
        compose.onNodeWithContentDescription("Borrar búsqueda").assertDoesNotExist()
        assertEquals(
            "",
            vocabulary.list.searchField.text
                .toString(),
        )
    }

    @Test
    fun `sin coincidencias, Quitar filtros vacia la busqueda y los chips`() {
        compose.onNodeWithText("Dominada").performClick()
        search("ubu")
        compose.onNodeWithText("Ninguna palabra coincide").assertIsDisplayed()

        compose.onNodeWithText("Quitar filtros").performClick()
        compose.waitForIdle()

        listOf(UBUNG, HAUS).forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithContentDescription("Borrar búsqueda").assertDoesNotExist()
    }

    @Test
    fun `la busqueda se mantiene al cambiar de pestaña`() {
        search("ubu")
        compose.onNodeWithText("Práctica").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Vocabulario").performClick()
        compose.waitForIdle()

        compose.onNodeWithContentDescription(SEARCH).assertTextContains("ubu")
        compose.onNodeWithText(UBUNG).assertIsDisplayed()
        compose.onNodeWithText(HAUS).assertDoesNotExist()
    }

    @Test
    fun `la busqueda sobrevive a la muerte del proceso`() {
        search("ubu")

        list = vocabulary.restoredList()
        compose.waitForIdle()

        compose.onNodeWithContentDescription(SEARCH).assertTextContains("ubu")
        compose.onNodeWithText(UBUNG).assertIsDisplayed()
        compose.onNodeWithText(HAUS).assertDoesNotExist()
    }

    @Test
    fun `con una palabra abierta encima, atras cierra primero su formulario`() {
        search("ubu")
        compose.onNodeWithText(UBUNG).performClick()
        compose.waitForIdle()

        Espresso.pressBack()
        compose.waitForIdle()

        compose.onNodeWithText("Editar palabra").assertDoesNotExist()
        compose.onNodeWithContentDescription(SEARCH).assertTextContains("ubu")
    }

    @Test
    fun `con el teclado abierto, Añadir queda justo encima de el`() {
        val button = compose.onNodeWithText("Añadir")
        val gap = compose.onNodeWithText("Práctica").getUnclippedBoundsInRoot().top - button.getUnclippedBoundsInRoot().bottom
        search("ubu")

        openKeyboard(height = 330)

        val distance = (891 - 330).dp - button.assertIsDisplayed().getUnclippedBoundsInRoot().bottom
        // La etiqueta de la barra no está en su borde: el hueco es algo menor.
        assertEquals("$distance", true, distance >= 0.dp && distance <= gap)
    }

    private fun search(text: String) {
        compose.onNodeWithContentDescription("Buscar").performClick()
        compose.onNodeWithContentDescription(SEARCH).performTextInput(text)
        compose.waitForIdle()
    }

    private fun back() {
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun openKeyboard(height: Int) {
        val insets =
            WindowInsetsCompat
                .Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, height))
                .setVisible(WindowInsetsCompat.Type.ime(), true)
                .build()
        compose.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(compose.activity.window.decorView, insets) }
        compose.waitForIdle()
    }
}
