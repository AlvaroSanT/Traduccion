package com.translateme.alvaro.app

import androidx.activity.ComponentActivity
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.espresso.Espresso
import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.game.GameConfig
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import com.translateme.alvaro.domain.practice.ObservePracticeStatus
import com.translateme.alvaro.domain.srs.SrsConfig
import com.translateme.alvaro.domain.vocabulary.AddWord
import com.translateme.alvaro.domain.vocabulary.DeleteWord
import com.translateme.alvaro.domain.vocabulary.FakeVocabularyRepository
import com.translateme.alvaro.domain.vocabulary.GetWord
import com.translateme.alvaro.domain.vocabulary.ObserveVocabulary
import com.translateme.alvaro.domain.vocabulary.UpdateWord
import com.translateme.alvaro.domain.vocabulary.newWord
import com.translateme.alvaro.feature.practice.PracticeViewModel
import com.translateme.alvaro.feature.vocabulary.VocabularyViewModel
import com.translateme.alvaro.feature.vocabulary.WordFormViewModel
import com.translateme.alvaro.ui.theme.AppTheme
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Instant
import java.util.Locale
import java.util.UUID

/** Práctica dentro de la navegación de verdad, con los repositorios en memoria. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-rES-w411dp-h891dp-hdpi")
class PracticeTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val accounts = FakeAccountRepository().apply { session.value = guestSession }
    private val languages = FakeLanguageRepository().apply { active.value = mapOf("guest" to "de") }
    private val words = FakeVocabularyRepository()
    private val reporter = FakeErrorReporter()
    private val spanish = Locale.forLanguageTag("es")
    private val clock = Clock.systemUTC()

    @Test
    fun `tocar un modo abre la partida a pantalla completa y atras vuelve a Practica`() {
        openPractice("uno", "dos", "tres", "cuatro")

        compose.onNodeWithText("Contrarreloj").performClick()

        compose.onNodeWithText("Contrarreloj").assertIsDisplayed()
        compose.onNodeWithText("Supervivencia").assertDoesNotExist()
        compose.onNodeWithText("Vocabulario").assertDoesNotExist()

        Espresso.pressBack()

        compose.onNodeWithText("Práctica").assertIsSelected()
    }

    @Test
    fun `con dos traducciones iguales no se puede jugar, y Añadir palabras abre el formulario en Vocabulario`() {
        openPractice("uno", "Uno", "dos", "tres")
        compose.onNodeWithText("Supervivencia").assertIsNotEnabled()

        compose.onNodeWithText("Añadir palabras").performClick()

        compose.onNode(hasText("Nueva palabra") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        compose.onNodeWithText("Vocabulario").assertIsSelected()
    }

    private fun openPractice(vararg translations: String) {
        runBlocking {
            translations.forEachIndexed {
                index,
                it,
                ->
                words.addWord("guest", newWord("$index", "de", "Umweg", it, null, spanish, Instant.EPOCH))
            }
        }
        val practice = PracticeViewModel(ObservePracticeStatus(accounts, languages, words, clock, reporter), GameConfig())
        val list = vocabularyViewModel(accounts, languages, words, reporter)
        val deleteWord = DeleteWord(accounts, words, clock, reporter)
        val addWord = AddWord(accounts, languages, words, { spanish }, { UUID.randomUUID().toString() }, clock, reporter)
        val updateWord = UpdateWord(accounts, words, { spanish }, clock, reporter)
        val getWord = GetWord(accounts, words, reporter)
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
                            vocabularyViewModel = { list },
                            wordFormViewModel = { wordId ->
                                viewModel { WordFormViewModel(wordId, addWord, updateWord, getWord, deleteWord, createSavedStateHandle()) }
                            },
                            practiceViewModel = { practice },
                        )
                    },
                )
            }
        }
        compose.onNodeWithText("Práctica").performClick()
    }
}
