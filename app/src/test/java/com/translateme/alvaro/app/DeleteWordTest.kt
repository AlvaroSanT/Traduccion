package com.translateme.alvaro.app

import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.translateme.alvaro.domain.vocabulary.newWord
import com.translateme.alvaro.ui.theme.AppTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.util.Locale

private const val UMWEG = "Umweg, rodeo, Nueva"
private const val DOCH = "doch, sí, Nueva"

/** Borrar desde la lista y desde el formulario de verdad, y lo que pasa al salir de Vocabulario. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-rES-w411dp-h891dp-mdpi")
class DeleteWordTest {
    @get:Rule
    val compose = createComposeRule()

    private val vocabulary = Vocabulary()

    @Before
    fun setUp() {
        runBlocking {
            listOf("Umweg" to "rodeo", "doch" to "sí").forEachIndexed { index, (term, translation) ->
                val word = newWord("$index", "de", term, translation, null, Locale.forLanguageTag("es"), Instant.EPOCH)
                vocabulary.add(word)
            }
        }
        compose.setContent {
            AppTheme {
                val backStacks = rememberMainBackStacks()
                val userMessages = remember { UserMessages() }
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
                            practiceViewModel = { vocabulary.practice },
                        )
                    },
                )
            }
        }
    }

    /** Un aviso abierto al acabar bloquearía el test siguiente. */
    @After
    fun closeSnackbar() {
        compose.mainClock.advanceTimeBy(15_000)
        compose.waitForIdle()
    }

    @Test
    fun `Borrar al editar cierra el formulario, y Deshacer devuelve la palabra`() {
        compose.onNodeWithText(UMWEG).performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Borrar").performClick()
        compose.waitForIdle()

        compose.onNode(isDialog()).assertDoesNotExist()
        compose.onNodeWithText(UMWEG).assertDoesNotExist()
        compose.onNodeWithText("Palabra borrada").assertIsDisplayed()

        compose.onNodeWithText("Deshacer").performClick()
        compose.waitForIdle()

        compose.onNodeWithText(UMWEG).assertIsDisplayed()
        compose.onNodeWithText("Palabra borrada").assertDoesNotExist()
    }

    @Test
    fun `lo borrado en la lista y al editar se deshace junto`() {
        swipe(UMWEG)
        compose.onNodeWithText(DOCH).performClick()
        compose.waitForIdle()
        // Abrir el formulario no es salir de Vocabulario.
        assertEquals(1, pendingDeletions())
        compose.onNodeWithContentDescription("Borrar").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("2 palabras borradas").assertIsDisplayed()
        compose.onNodeWithText("Aún no tienes palabras en Alemán").assertIsDisplayed()
        compose.onNodeWithText("Deshacer").performClick()
        compose.waitForIdle()

        listOf(UMWEG, DOCH, "2 palabras").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
    }

    @Test
    fun `al cambiar de destino se va el aviso y el borrado es definitivo`() {
        swipe(UMWEG)
        assertEquals(1, pendingDeletions())

        compose.onNodeWithText("Práctica").performClick()
        compose.waitForIdle()

        assertEquals(0, pendingDeletions())
        compose.onNodeWithText("Contrarreloj").assertIsDisplayed()
        compose.onNodeWithText("Palabra borrada").assertDoesNotExist()
    }

    @Test
    fun `cuando el aviso se va solo el borrado es definitivo`() {
        swipe(UMWEG)

        compose.mainClock.advanceTimeBy(15_000)
        compose.waitForIdle()

        compose.onNodeWithText("Palabra borrada").assertDoesNotExist()
        assertEquals(0, pendingDeletions())
        compose.onNodeWithText("1 palabra").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "es-rES-w1280dp-h800dp-land-mdpi")
    fun `con dos paneles, borrar en la lista la palabra abierta cierra su formulario, y borrar otra no`() {
        compose.onNodeWithText(UMWEG).performClick()
        compose.waitForIdle()

        swipe(DOCH)
        compose.onNodeWithText("Editar palabra").assertIsDisplayed()

        swipe(UMWEG)
        compose.onNodeWithText("Editar palabra").assertDoesNotExist()
        compose.onNodeWithText("2 palabras borradas").assertIsDisplayed()
    }

    private fun swipe(word: String) {
        compose.onNodeWithText(word).performTouchInput { swipeLeft() }
        compose.waitForIdle()
    }

    private fun pendingDeletions() = runBlocking { vocabulary.pendingDeletions() }
}
