package com.translateme.alvaro.app

import android.os.Bundle
import android.os.Looper
import android.view.View
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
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
import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import com.translateme.alvaro.domain.srs.SrsConfig
import com.translateme.alvaro.domain.vocabulary.AddWord
import com.translateme.alvaro.domain.vocabulary.FakeVocabularyRepository
import com.translateme.alvaro.domain.vocabulary.ObserveVocabulary
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import com.translateme.alvaro.feature.vocabulary.VocabularyViewModel
import com.translateme.alvaro.feature.vocabulary.WordFormEvent
import com.translateme.alvaro.feature.vocabulary.WordFormViewModel
import com.translateme.alvaro.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowViewRootImpl
import java.time.Clock
import java.time.Duration
import java.util.Locale
import java.util.UUID

private const val PHONE = "es-rES-w411dp-h891dp-mdpi"
private const val TABLET = "es-rES-w1280dp-h800dp-land-mdpi"

/** Vocabulario y el formulario de verdad, con sus ViewModels y los repositorios en memoria. */
private class Vocabulary {
    private val accounts = FakeAccountRepository().apply { session.value = guestSession }
    private val languages = FakeLanguageRepository().apply { active.value = mapOf("guest" to "de") }
    private val words = FakeVocabularyRepository()
    private val reporter = FakeErrorReporter()
    private val spanish = Locale.forLanguageTag("es")

    val list = VocabularyViewModel(ObserveVocabulary(accounts, languages, words, reporter), SrsConfig(), { spanish })
    val addWord =
        AddWord(accounts, languages, words, { spanish }, { UUID.randomUUID().toString() }, Clock.systemUTC(), reporter)
}

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class AddWordTest {
    @get:Rule
    val compose = createComposeRule()

    private val vocabulary = Vocabulary()

    @Test
    fun `Añadir abre un sheet con el foco en el termino, y al guardar se cierra y la palabra aparece`() {
        show()
        compose.onNodeWithText("Añadir").performClick()

        compose.onNode(hasText("Nueva palabra") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        focusSheetWindow()
        field("Término").assertIsFocused()
        val inputMethodManager = RuntimeEnvironment.getApplication().getSystemService(InputMethodManager::class.java)
        assertTrue("Teclado", shadowOf(inputMethodManager).isSoftInputVisible)
        compose.onNodeWithText("Guardar").assertIsNotEnabled()

        save("Umweg", "rodeo", type = "Sustantivo")

        compose.onNodeWithText("Nueva palabra").assertDoesNotExist()
        compose.onNodeWithText("Umweg, rodeo, Sustantivo, Nueva").assertIsDisplayed()
    }

    @Test
    fun `se pueden añadir dos seguidas, y el formulario vuelve a estar vacio`() {
        show()
        compose.onNodeWithText("Añadir").performClick()
        save("Umweg", "rodeo")

        compose.onNodeWithText("Añadir").performClick()
        compose.onNodeWithText("Guardar").assertIsNotEnabled()
        save("doch", "sí")

        listOf("2 palabras", "Umweg, rodeo, Nueva", "doch, sí, Nueva").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
    }

    @Test
    fun `la X cierra sin guardar`() {
        show()
        compose.onNodeWithText("Añadir").performClick()
        field("Término").performTextInput("Umweg")

        compose.onNodeWithContentDescription("Cerrar").performClick()

        compose.onNodeWithText("Nueva palabra").assertDoesNotExist()
        compose.onNodeWithText("Aún no tienes palabras en Alemán").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `con dos paneles se abre al lado, y al guardar el panel vuelve a estar vacio`() {
        show()
        repeat(2) { compose.onNodeWithText("Añadir").performClick() }
        compose.onNode(isDialog()).assertDoesNotExist()
        field("Término").assertIsFocused()

        save("Umweg", "rodeo")

        compose.onNodeWithText("Selecciona una palabra o añade una nueva").assertIsDisplayed()
        compose.onNodeWithText("Umweg, rodeo, Nueva").assertIsDisplayed()
    }

    @Test
    fun `con el teclado abierto se ven los dos campos y Guardar encima de el`() {
        show()
        compose.onNodeWithText("Añadir").performClick()
        compose.waitForIdle()

        openKeyboard(ShadowDialog.getLatestDialog().window!!.decorView, height = 330)

        listOf(field("Término"), field("Traducción"), compose.onNodeWithText("Guardar")).forEach {
            val bounds = it.assertIsDisplayed().getUnclippedBoundsInRoot()
            assertTrue("$bounds", bounds.bottom <= (891 - 330).dp)
        }
    }

    /** El sistema pasa el foco a la ventana del sheet; Robolectric, no. */
    private fun focusSheetWindow() {
        val decorView = ShadowDialog.getLatestDialog().window!!.decorView
        compose.runOnUiThread { Shadow.extract<ShadowViewRootImpl>(decorView.parent).callWindowFocusChanged(true) }
    }

    private fun openKeyboard(
        view: View,
        height: Int,
    ) {
        val insets =
            WindowInsetsCompat
                .Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, height))
                .setVisible(WindowInsetsCompat.Type.ime(), true)
                .build()
        compose.runOnUiThread { ViewCompat.dispatchApplyWindowInsets(view, insets) }
        compose.waitForIdle()
    }

    private fun save(
        term: String,
        translation: String,
        type: String? = null,
    ) {
        field("Término").performTextInput(term)
        field("Traducción").performTextInput(translation)
        type?.let { compose.onNodeWithText(it).performClick() }
        compose.onNodeWithText("Guardar").assertIsEnabled().performClick()
        compose.waitForIdle()
    }

    private fun field(label: String) = compose.onNode(hasSetTextAction() and hasText(label))

    private fun show() =
        compose.setContent {
            AppTheme {
                val backStacks = rememberMainBackStacks()
                MainNavigation(
                    remember { UserMessages() },
                    backStacks,
                    entryProvider = { key, snackbarHostState ->
                        mainEntry(
                            key,
                            snackbarHostState,
                            backStacks,
                            onVocabularyEmptyChange = {},
                            vocabularyViewModel = { vocabulary.list },
                            wordFormViewModel = { viewModel { WordFormViewModel(vocabulary.addWord, createSavedStateHandle()) } },
                        )
                    },
                )
            }
        }
}

/** Va aparte porque la regla de Compose no puede recrear su `Activity`. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class WordFormProcessDeathTest {
    @Test
    fun `el texto y el tipo siguen ahi cuando el sistema mata el proceso`() {
        val first = Robolectric.buildActivity(AddWordActivity::class.java).setup()
        settle()
        val original = first.get().form
        original.termField.setTextAndPlaceCursorAtEnd("Umweg")
        original.translationField.setTextAndPlaceCursorAtEnd("rodeo")
        original.onEvent(WordFormEvent.PartOfSpeechToggled(PartOfSpeech.NOUN))
        settle()
        val saved = Bundle()
        first
            .pause()
            .stop()
            .saveInstanceState(saved)
            .destroy()
        settle()

        val second = Robolectric.buildActivity(AddWordActivity::class.java).setup(saved)
        settle()

        val restored = second.get().form
        assertNotSame(original, restored)
        assertEquals("Umweg", restored.termField.text.toString())
        assertEquals("rodeo", restored.translationField.text.toString())
        assertEquals(PartOfSpeech.NOUN, restored.uiState.value.partOfSpeech)
        assertTrue(restored.uiState.value.canSave)
        second.pause().stop().destroy()
        // Compose reparte su trabajo con un estado común a todo el proceso: lo pendiente bloquearía el test siguiente.
        settle()
    }

    private fun settle() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
}

class AddWordActivity : ComponentActivity() {
    lateinit var form: WordFormViewModel

    private val vocabulary = Vocabulary()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AppTheme {
                val backStacks = rememberMainBackStacks()
                LaunchedEffect(Unit) { if (savedInstanceState == null) backStacks.openWordForm() }
                MainNavigation(
                    remember { UserMessages() },
                    backStacks,
                    entryProvider = { key, snackbarHostState ->
                        mainEntry(
                            key,
                            snackbarHostState,
                            backStacks,
                            onVocabularyEmptyChange = {},
                            vocabularyViewModel = { vocabulary.list },
                            wordFormViewModel = {
                                viewModel { WordFormViewModel(vocabulary.addWord, createSavedStateHandle()) }.also { form = it }
                            },
                        )
                    },
                )
            }
        }
    }
}
