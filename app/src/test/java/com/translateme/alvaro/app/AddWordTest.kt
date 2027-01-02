package com.translateme.alvaro.app

import android.content.Intent
import android.os.Bundle
import android.os.Looper
import android.view.View
import android.view.inputmethod.InputMethodManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsMatcher.Companion.keyNotDefined
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.FakeConnectivity
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.game.GameConfig
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import com.translateme.alvaro.domain.language.FakeModelRepository
import com.translateme.alvaro.domain.language.GetAvailableLanguages
import com.translateme.alvaro.domain.language.LanguageRepository
import com.translateme.alvaro.domain.language.ModelRepository
import com.translateme.alvaro.domain.language.ObserveActiveLanguage
import com.translateme.alvaro.domain.language.ObserveModelStatus
import com.translateme.alvaro.domain.language.ObserveStudyLanguages
import com.translateme.alvaro.domain.language.RetryModelDownload
import com.translateme.alvaro.domain.language.SelectStudyLanguage
import com.translateme.alvaro.domain.practice.ObservePracticeStatus
import com.translateme.alvaro.domain.srs.FsrsState
import com.translateme.alvaro.domain.srs.SrsConfig
import com.translateme.alvaro.domain.translation.FakeTranslator
import com.translateme.alvaro.domain.translation.TranslateWord
import com.translateme.alvaro.domain.translation.TranslationCandidate
import com.translateme.alvaro.domain.translation.TranslationResult
import com.translateme.alvaro.domain.translation.TranslationSource
import com.translateme.alvaro.domain.vocabulary.AddWord
import com.translateme.alvaro.domain.vocabulary.ConfirmDeletions
import com.translateme.alvaro.domain.vocabulary.DeleteWord
import com.translateme.alvaro.domain.vocabulary.FakeVocabularyRepository
import com.translateme.alvaro.domain.vocabulary.GetWord
import com.translateme.alvaro.domain.vocabulary.ObservePendingDeletionCount
import com.translateme.alvaro.domain.vocabulary.ObserveVocabulary
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import com.translateme.alvaro.domain.vocabulary.UndoDeletions
import com.translateme.alvaro.domain.vocabulary.UpdateWord
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import com.translateme.alvaro.domain.vocabulary.Word
import com.translateme.alvaro.domain.vocabulary.newWord
import com.translateme.alvaro.feature.language.LanguagePickerViewModel
import com.translateme.alvaro.feature.practice.PracticeViewModel
import com.translateme.alvaro.feature.vocabulary.SuggestionsUi
import com.translateme.alvaro.feature.vocabulary.VocabularyViewModel
import com.translateme.alvaro.feature.vocabulary.WordFormEvent
import com.translateme.alvaro.feature.vocabulary.WordFormUiState
import com.translateme.alvaro.feature.vocabulary.WordFormViewModel
import com.translateme.alvaro.ui.theme.AppTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowViewRootImpl
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.Locale
import java.util.UUID

private const val PHONE = "es-rES-w411dp-h891dp-mdpi"
private const val TABLET = "es-rES-w1280dp-h800dp-land-mdpi"

/** El de la lista, con los repositorios que se le den. */
internal fun vocabularyViewModel(
    accounts: AccountRepository,
    languages: LanguageRepository,
    words: VocabularyRepository,
    reporter: ErrorReporter,
    models: ModelRepository = FakeModelRepository(),
    savedState: SavedStateHandle = SavedStateHandle(),
) = VocabularyViewModel(
    ObserveVocabulary(accounts, languages, words, { Locale.forLanguageTag("es") }, SrsConfig(), reporter),
    ObserveActiveLanguage(accounts, languages, reporter),
    ObserveModelStatus(models, { Locale.forLanguageTag("es") }, reporter),
    ObservePendingDeletionCount(accounts, words, reporter),
    DeleteWord(accounts, words, Clock.systemUTC(), reporter),
    UndoDeletions(accounts, words, reporter),
    ConfirmDeletions(accounts, words, Clock.systemUTC(), reporter),
    SrsConfig(),
    { Locale.forLanguageTag("es") },
    CoroutineScope(Dispatchers.Unconfined),
    savedState,
)

/** Vocabulario y el formulario de verdad, con sus ViewModels y los repositorios en memoria. */
internal class Vocabulary {
    private val accounts = FakeAccountRepository().apply { session.value = guestSession }
    val languages = FakeLanguageRepository().apply { active.value = mapOf("guest" to "de") }
    val models = FakeModelRepository()
    val userMessages = UserMessages()
    private val words = FakeVocabularyRepository()
    private val reporter = FakeErrorReporter()
    private val spanish = Locale.forLanguageTag("es")

    private val listState = SavedStateHandle()
    val list = vocabularyViewModel(accounts, languages, words, reporter, models, listState)

    /** El de la lista tras la muerte del proceso. */
    fun restoredList(): VocabularyViewModel {
        val saved = SavedStateHandle.createHandle(listState.savedStateProvider().saveState(), null)
        return vocabularyViewModel(accounts, languages, words, reporter, models, saved)
    }

    private val confirmDeletions = ConfirmDeletions(accounts, words, Clock.systemUTC(), reporter)
    private val deleteWord = DeleteWord(accounts, words, Clock.systemUTC(), reporter)
    private val addWord =
        AddWord(accounts, languages, words, { spanish }, { UUID.randomUUID().toString() }, Clock.systemUTC(), reporter)
    private val updateWord = UpdateWord(accounts, words, { spanish }, Clock.systemUTC(), reporter)
    private val getWord = GetWord(accounts, words, reporter)

    /** Si no se dice otra cosa, no se puede traducir. */
    val translator = FakeTranslator()
    private val translateWord =
        TranslateWord(accounts, languages, translator, FakeTranslator(), FakeConnectivity(), { spanish }, reporter)

    suspend fun add(word: Word) = words.addWord("guest", word)

    val practice by lazy {
        PracticeViewModel(ObservePracticeStatus(accounts, languages, words, Clock.systemUTC(), reporter), GameConfig())
    }

    suspend fun pendingDeletions() = words.observePendingDeletionCount("guest").first()

    suspend fun confirmDeletions() = confirmDeletions.invoke()

    fun deleteOnAnotherDevice(id: String) = words.deleteWord(id)

    fun languagePicker() =
        LanguagePickerViewModel(
            isFirstTime = false,
            ObserveStudyLanguages(accounts, languages, reporter),
            ObserveModelStatus(models, { spanish }, reporter),
            GetAvailableLanguages { spanish },
            SelectStudyLanguage(accounts, languages, words, models, FakeConnectivity(), { spanish }, Clock.systemUTC(), reporter),
            RetryModelDownload(models, { spanish }, reporter),
            { spanish },
            ConfigModule.downloadNotice(userMessages),
            CoroutineScope(Dispatchers.Unconfined),
        )

    fun form(
        wordId: String?,
        savedState: SavedStateHandle,
    ) = WordFormViewModel(wordId, addWord, updateWord, getWord, deleteWord, translateWord, savedState)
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
    fun `solo con el termino, la traduccion y el tipo se rellenan solos y se puede guardar`() {
        vocabulary.translator.answer = { HOUSE }
        show()
        compose.onNodeWithText("Añadir").performClick()

        field("Término").performTextInput("Haus")
        compose.waitUntil(5_000) { compose.onAllNodesWithText("hogar").fetchSemanticsNodes().isNotEmpty() }

        field("Traducción").assertTextContains("casa")
        compose.onNodeWithText("Sustantivo").assertIsSelected()
        compose.onNodeWithText("Guardar").assertIsEnabled().performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Haus, casa, Sustantivo, Nueva").assertIsDisplayed()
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
        compose.onNodeWithText("Descartar").performClick()

        compose.onNodeWithText("Nueva palabra").assertDoesNotExist()
        compose.onNodeWithText("Aún no tienes palabras en Alemán").assertIsDisplayed()
    }

    @Test
    fun `la X sin nada escrito cierra sin preguntar`() {
        show()
        compose.onNodeWithText("Añadir").performClick()

        compose.onNodeWithContentDescription("Cerrar").performClick()

        compose.onNodeWithText("Descartar").assertDoesNotExist()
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
    fun `guardar una palabra repetida avisa, y Editar lleva a editar la que ya estaba`() {
        show()
        compose.onNodeWithText("Añadir").performClick()
        save("Umweg", "rodeo", type = "Sustantivo")
        compose.onNodeWithText("Añadir").performClick()
        save(" umweg", "Rodeo")

        compose.onNodeWithText("Ya tienes esta palabra").assertIsDisplayed()
        compose.onNodeWithText("Cancelar").performClick()
        field(" umweg").assertIsDisplayed()

        compose.onNodeWithText("Guardar").performClick()
        compose.onNodeWithText("Editar").performClick()
        compose.waitForIdle()

        assertEditing("Umweg", "rodeo", "Sustantivo")
        compose.onNodeWithContentDescription("Cerrar").performClick()
        compose.onNodeWithText("Editar palabra").assertDoesNotExist()
        compose.onNodeWithText("Umweg, rodeo, Sustantivo, Nueva").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `con dos paneles, Editar cambia el formulario por el de la palabra que ya estaba`() {
        show()
        repeat(2) {
            compose.onNodeWithText("Añadir").performClick()
            save("Umweg", "rodeo", type = "Sustantivo")
        }

        compose.onNodeWithText("Editar").performClick()
        compose.waitForIdle()

        assertEditing("Umweg", "rodeo", "Sustantivo")
    }

    @Test
    fun `Editar palabra sale entero, con Guardar a la vista y sin parada a media altura`() {
        show()
        repeat(2) {
            compose.onNodeWithText("Añadir").performClick()
            save("Umweg", "rodeo", type = "Sustantivo")
        }

        compose.onNodeWithText("Editar").performClick()
        compose.waitForIdle()

        compose.onNodeWithText("Editar palabra").assertIsDisplayed()
        val save = compose.onNodeWithText("Guardar").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("$save", save.bottom <= 891.dp)
        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Collapse)).assertDoesNotExist()
    }

    @Test
    fun `tocar una palabra la abre para editarla, y al guardar se cierra y la lista cambia sin perder el progreso`() {
        givenWords()
        show()
        compose.onNodeWithText("Umweg, rodeo, Sustantivo, Dominada").performClick()
        compose.waitForIdle()
        assertEditing("Umweg", "rodeo", "Sustantivo")
        compose.onNode(hasText("Editar palabra") and hasAnyAncestor(isDialog())).assertIsDisplayed()

        replaceTranslation("desvío")

        compose.onNodeWithText("Editar palabra").assertDoesNotExist()
        compose.onNodeWithText("Umweg, desvío, Sustantivo, Dominada").assertIsDisplayed()
        compose.onNodeWithText("2 palabras").assertIsDisplayed()
    }

    @Test
    fun `una edicion que coincide con otra palabra avisa y no se guarda`() {
        givenWords()
        show()
        compose.onNodeWithText("Umweg, rodeo, Sustantivo, Dominada").performClick()
        field("Término").performTextReplacement("doch")

        replaceTranslation("sí")

        compose.onNodeWithText("Ya tienes esta palabra").assertIsDisplayed()
        compose.onNodeWithText("«doch» → «sí»").assertIsDisplayed()
    }

    @Test
    fun `si se ha borrado en otro dispositivo, al guardar se cierra y avisa`() {
        givenWords()
        show()
        compose.onNodeWithText("Umweg, rodeo, Sustantivo, Dominada").performClick()
        compose.waitForIdle()
        vocabulary.deleteOnAnotherDevice("1")

        replaceTranslation("desvío")

        compose.onNodeWithText("Editar palabra").assertDoesNotExist()
        val message = compose.onNodeWithText("Esta palabra se ha borrado en otro dispositivo").assertIsDisplayed()
        compose.onNodeWithText("1 palabra").assertIsDisplayed()

        // Sale una sola vez. Además, si quedara abierto al acabar, bloquearía el test siguiente.
        compose.mainClock.advanceTimeBy(15_000)
        compose.waitForIdle()
        message.assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `con dos paneles, tocar palabras cambia el detalle y resalta la que se ve`() {
        givenWords()
        show()

        compose.onNodeWithText("Umweg, rodeo, Sustantivo, Dominada").performClick().assertIsSelected()
        assertEditing("Umweg", "rodeo", "Sustantivo")
        compose.onNode(isDialog()).assertDoesNotExist()

        compose.onNodeWithText("doch, sí, Adverbio, Nueva").performClick().assertIsSelected()
        assertEditing("doch", "sí", "Adverbio")
        compose.onNodeWithText("Umweg, rodeo, Sustantivo, Dominada").assert(keyNotDefined(SemanticsProperties.Selected))

        replaceTranslation("sin embargo")
        compose.onNodeWithText("Selecciona una palabra o añade una nueva").assertIsDisplayed()
        // Al volver a abrirla se ve lo guardado, no lo del formulario anterior.
        compose.onNodeWithText("doch, sin embargo, Adverbio, Nueva").performClick()
        assertEditing("doch", "sin embargo", "Adverbio")
    }

    private fun givenWords() =
        runBlocking {
            val mastered = WORD.srs.copy(fsrsState = FsrsState.REVIEW, stability = 150.0, reps = 9)
            vocabulary.add(WORD.copy(srs = mastered))
            vocabulary.add(newWord("2", "de", "doch", "sí", PartOfSpeech.ADVERB, Locale.forLanguageTag("es"), Instant.EPOCH))
        }

    /** Cambia la traducción de la palabra abierta y guarda. */
    private fun replaceTranslation(translation: String) {
        field("Traducción").performTextReplacement(translation)
        compose.onNodeWithText("Guardar").assertIsEnabled().performClick()
        compose.waitForIdle()
    }

    private fun assertEditing(
        term: String,
        translation: String,
        type: String,
    ) {
        compose.onNodeWithText("Editar palabra").assertIsDisplayed()
        compose.onNodeWithText("Nueva palabra").assertDoesNotExist()
        field("Término").assertTextContains(term)
        field("Traducción").assertTextContains(translation)
        compose.onNodeWithText(type).assertIsSelected()
        compose.onNodeWithText("Guardar").assertIsNotEnabled()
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
        val second = killAndRestore(first)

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

    @Test
    fun `si la traduccion no era manual, al volver se pide otra vez y se conserva la que se habia elegido`() {
        val first = Robolectric.buildActivity(AddWordActivity::class.java).setup()
        settle()
        first
            .get()
            .vocabulary.translator.answer = { HOUSE }
        val original = first.get().form
        original.termField.setTextAndPlaceCursorAtEnd("Haus")
        settle()
        original.onEvent(WordFormEvent.CandidateSelected(1))
        settle()
        val second = killAndRestore(first) { vocabulary.translator.answer = { HOUSE } }

        val restored = second.get().form
        assertNotSame(original, restored)
        assertEquals(1, (restored.uiState.value.suggestions as SuggestionsUi.Candidates).selectedIndex)
        assertEquals("hogar", restored.translationField.text.toString())
        second.pause().stop().destroy()
        settle()
    }

    @Test
    fun `si al volver no se puede traducir, se conserva la candidata que se habia elegido`() {
        val first = Robolectric.buildActivity(AddWordActivity::class.java).setup()
        settle()
        first
            .get()
            .vocabulary.translator.answer = { HOUSE }
        val original = first.get().form
        original.termField.setTextAndPlaceCursorAtEnd("Haus")
        settle()
        original.onEvent(WordFormEvent.CandidateSelected(1))
        settle()
        val second = killAndRestore(first)

        val restored = second.get().form
        assertNotSame(original, restored)
        assertEquals("hogar", restored.translationField.text.toString())
        assertEquals(WordFormUiState(partOfSpeech = PartOfSpeech.NOUN, canSave = true), restored.uiState.value)
        second.pause().stop().destroy()
        settle()
    }

    @Test
    fun `si el termino cambio justo antes, al volver no se conserva la candidata del anterior`() {
        val first = Robolectric.buildActivity(AddWordActivity::class.java).setup()
        settle()
        first
            .get()
            .vocabulary.translator.answer = { HOUSE }
        val original = first.get().form
        original.termField.setTextAndPlaceCursorAtEnd("Haus")
        settle()
        original.termField.setTextAndPlaceCursorAtEnd("Maus")
        val second = killAndRestore(first)

        val restored = second.get().form
        assertNotSame(original, restored)
        assertEquals("Maus", restored.termField.text.toString())
        assertEquals("", restored.translationField.text.toString())
        assertEquals(WordFormUiState(suggestions = SuggestionsUi.Error), restored.uiState.value)
        second.pause().stop().destroy()
        settle()
    }

    @Test
    fun `al editar siguen ahi los cambios, no se vuelve a cargar la palabra`() {
        val intent = Intent().putExtra(EDIT, true)
        val first = Robolectric.buildActivity(AddWordActivity::class.java, intent).setup()
        settle()
        val original = first.get().form
        assertEquals("Umweg", original.termField.text.toString())
        original.termField.setTextAndPlaceCursorAtEnd("Umwege")
        original.onEvent(WordFormEvent.PartOfSpeechToggled(PartOfSpeech.NOUN))
        settle()

        val second = killAndRestore(first)

        val restored = second.get().form
        assertNotSame(original, restored)
        assertEquals("Umwege", restored.termField.text.toString())
        assertEquals("rodeo", restored.translationField.text.toString())
        assertEquals(WordFormUiState(isEditing = true, canSave = true), restored.uiState.value)

        // También recuerda cómo era: sin cambios no se puede guardar.
        restored.termField.setTextAndPlaceCursorAtEnd("Umweg")
        restored.onEvent(WordFormEvent.PartOfSpeechToggled(PartOfSpeech.NOUN))
        settle()
        assertEquals(WordFormUiState(isEditing = true, partOfSpeech = PartOfSpeech.NOUN), restored.uiState.value)
        second.pause().stop().destroy()
        settle()
    }

    @Test
    fun `al editar, si se habia elegido una candidata, al volver se pide otra vez y se conserva`() {
        val first = Robolectric.buildActivity(AddWordActivity::class.java, Intent().putExtra(EDIT, true)).setup()
        settle()
        first
            .get()
            .vocabulary.translator.answer = { HOUSE }
        val original = first.get().form
        original.termField.setTextAndPlaceCursorAtEnd("Haus")
        settle()
        original.onEvent(WordFormEvent.CandidateSelected(1))
        settle()
        val second = killAndRestore(first) { vocabulary.translator.answer = { HOUSE } }

        val restored = second.get().form
        assertNotSame(original, restored)
        assertEquals(1, (restored.uiState.value.suggestions as SuggestionsUi.Candidates).selectedIndex)
        assertEquals("hogar", restored.translationField.text.toString())
        second.pause().stop().destroy()
        settle()
    }

    private fun killAndRestore(
        first: ActivityController<AddWordActivity>,
        prepare: AddWordActivity.() -> Unit = {},
    ): ActivityController<AddWordActivity> {
        val saved = Bundle()
        first
            .pause()
            .stop()
            .saveInstanceState(saved)
            .destroy()
        settle()
        val second = Robolectric.buildActivity(AddWordActivity::class.java, first.intent)
        second.get().prepare()
        return second.setup(saved).also { settle() }
    }

    private fun settle() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
}

private const val EDIT = "edit"
private val HOUSE =
    TranslationResult.Success(
        TranslationSource.ONLINE,
        listOf(TranslationCandidate("casa", PartOfSpeech.NOUN), TranslationCandidate("hogar", PartOfSpeech.NOUN)),
    )
private val WORD = newWord("1", "de", "Umweg", "rodeo", PartOfSpeech.NOUN, Locale.forLanguageTag("es"), Instant.EPOCH)

class AddWordActivity : ComponentActivity() {
    lateinit var form: WordFormViewModel

    internal val vocabulary = Vocabulary()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AppTheme {
                val backStacks = rememberMainBackStacks()
                LaunchedEffect(Unit) {
                    if (intent.getBooleanExtra(EDIT, false)) vocabulary.add(WORD)
                    if (savedInstanceState == null) backStacks.open(WordFormKey(WORD.id.takeIf { intent.hasExtra(EDIT) }))
                }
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
                            wordFormViewModel = { wordId ->
                                viewModel { vocabulary.form(wordId, createSavedStateHandle()) }.also { form = it }
                            },
                        )
                    },
                )
            }
        }
    }
}
