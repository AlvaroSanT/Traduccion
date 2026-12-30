package com.translateme.alvaro.app

import android.os.Looper
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.espresso.Espresso
import com.translateme.alvaro.IdleMainLooperRule
import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.FakeConnectivity
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.game.GameConfig
import com.translateme.alvaro.domain.game.GameEngine
import com.translateme.alvaro.domain.game.QuestionFactory
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import com.translateme.alvaro.domain.practice.FinishGame
import com.translateme.alvaro.domain.practice.ObservePracticeStatus
import com.translateme.alvaro.domain.practice.StartGame
import com.translateme.alvaro.domain.srs.FsrsScheduler
import com.translateme.alvaro.domain.srs.QueueCandidate
import com.translateme.alvaro.domain.srs.Rating
import com.translateme.alvaro.domain.srs.ReviewLog
import com.translateme.alvaro.domain.srs.SrsConfig
import com.translateme.alvaro.domain.srs.SrsState
import com.translateme.alvaro.domain.translation.FakeTranslator
import com.translateme.alvaro.domain.translation.TranslateWord
import com.translateme.alvaro.domain.vocabulary.AddWord
import com.translateme.alvaro.domain.vocabulary.DeleteWord
import com.translateme.alvaro.domain.vocabulary.FakeVocabularyRepository
import com.translateme.alvaro.domain.vocabulary.GetWord
import com.translateme.alvaro.domain.vocabulary.ObserveVocabulary
import com.translateme.alvaro.domain.vocabulary.UpdateWord
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import com.translateme.alvaro.domain.vocabulary.Word
import com.translateme.alvaro.domain.vocabulary.newWord
import com.translateme.alvaro.feature.game.GameViewModel
import com.translateme.alvaro.feature.practice.PracticeViewModel
import com.translateme.alvaro.feature.vocabulary.VocabularyViewModel
import com.translateme.alvaro.feature.vocabulary.WordFormViewModel
import com.translateme.alvaro.ui.theme.AppTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.Locale
import java.util.UUID
import kotlin.random.Random

/** Práctica dentro de la navegación de verdad, con los repositorios en memoria. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-rES-w411dp-h891dp-hdpi")
class PracticeTest {
    @get:Rule(order = 0)
    val idleMainLooper = IdleMainLooperRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val accounts = FakeAccountRepository().apply { session.value = guestSession }
    private val languages = FakeLanguageRepository().apply { active.value = mapOf("guest" to "de") }
    private val words = FakeVocabularyRepository()
    private val reporter = FakeErrorReporter()
    private val userMessages = UserMessages()

    /** Lo que pasa justo antes de leer las palabras de la partida. */
    private var beforeGame: () -> Unit = {}
    private var saveError: Exception? = null
    private val gameWords =
        object : VocabularyRepository by words {
            override suspend fun getQueueCandidates(
                userId: String,
                languageCode: String,
            ): List<QueueCandidate> {
                beforeGame()
                return words.getQueueCandidates(userId, languageCode)
            }

            override suspend fun addReviews(
                userId: String,
                reviews: List<ReviewLog>,
                srsAfter: (Word, List<ReviewLog>) -> SrsState,
            ) {
                saveError?.let { throw it }
                words.addReviews(userId, reviews, srsAfter)
            }
        }
    private val translations = arrayOf("uno", "dos", "tres", "cuatro")
    private val spanish = Locale.forLanguageTag("es")
    private val clock = Clock.systemUTC()

    @Test
    fun `tocar un modo abre la partida a pantalla completa y atras vuelve a Practica`() {
        openPractice("uno", "dos", "tres", "cuatro", sameTerm = false)

        compose.onNodeWithText("Contrarreloj").performClick()

        compose.onNodeWithText("15 s").assertIsDisplayed()
        compose.onNodeWithText("Término de uno").assertIsDisplayed()
        compose.onNodeWithText("Supervivencia").assertDoesNotExist()
        compose.onNodeWithText("Vocabulario").assertDoesNotExist()

        surrenderWithBack()

        compose.onNodeWithText("Práctica").assertIsSelected()
        assertEquals(emptyList<ReviewLog>(), words.savedReviews)
    }

    @Test
    fun `S8 al responder la ultima palabra se guardan los repasos y se ve el resumen`() {
        openPractice(*translations, sameTerm = false)
        compose.onNodeWithText("Supervivencia").performClick()

        // Las nuevas salen de la más antigua a la más reciente.
        translations.forEach { translation ->
            compose.onNodeWithText("Término de $translation").assertIsDisplayed()
            compose.onNodeWithText(translation).performClick()
            passFeedback()
        }

        compose.onNodeWithText("4 aciertos").assertIsDisplayed()
        compose.onNodeWithText("¡Has repasado todo tu vocabulario!").assertIsDisplayed()
        compose.onNodeWithText("Vocabulario").assertDoesNotExist()
        assertEquals(listOf(Rating.GOOD, Rating.GOOD, Rating.GOOD, Rating.GOOD), words.savedReviews.map { it.rating })
    }

    @Test
    fun `al rendirse sin responder nada se ve el resumen vacio, y Volver va a Practica`() {
        openPractice(*translations, sameTerm = false)
        compose.onNodeWithText("Supervivencia").performClick()

        compose.onNodeWithText("Término de uno").assertIsDisplayed()
        Espresso.pressBack()
        compose.onNodeWithText("Seguir jugando").performClick()
        compose.onNodeWithText("¿Te rindes?").assertDoesNotExist()
        compose.onNodeWithText("Término de uno").assertIsDisplayed()

        compose.onNodeWithContentDescription("Rendirse").performClick()
        compose.onNodeWithText("Rendirse").performClick()

        compose.onNodeWithText("0 aciertos").assertIsDisplayed()
        compose.onNodeWithText("0 fallos").assertIsDisplayed()
        compose.onNodeWithText("Volver").performClick()
        compose.onNodeWithText("Práctica").assertIsSelected()
    }

    @Test
    fun `Volver cierra el resumen y va a Practica`() {
        playWholeGame()

        compose.onNodeWithText("Volver").performClick()

        compose.onNodeWithText("Práctica").assertIsSelected()
    }

    @Test
    fun `atras en el resumen va a Practica, no a la partida`() {
        playWholeGame()

        Espresso.pressBack()

        compose.onNodeWithText("Práctica").assertIsSelected()
    }

    @Test
    fun `Jugar otra vez empieza otra partida del mismo modo, y al dejarla se vuelve a Practica`() {
        playWholeGame()

        compose.onNodeWithText("Jugar otra vez").performClick()

        compose.onNodeWithText("¿Qué significa?").assertIsDisplayed()
        compose.onNodeWithContentDescription("3 de 3 vidas").assertIsDisplayed()
        compose.onNodeWithContentDescription("0 aciertos").assertIsDisplayed()

        surrenderWithBack()

        compose.onNodeWithText("Práctica").assertIsSelected()
    }

    @Test
    fun `si al empezar ya no hay palabras suficientes vuelve a Practica con el aviso`() {
        openPractice("uno", "dos", "tres", "cuatro", sameTerm = false)
        beforeGame = { words.deleteWord("0") }

        compose.onNodeWithText("Supervivencia").performClick()

        compose.onNodeWithText("Práctica").assertIsSelected()
        compose.onNodeWithText("Ya no tienes suficientes palabras para jugar").assertIsDisplayed()
    }

    @Test
    fun `si falla el guardado, el resumen lo dice y Reintentar lo guarda`() {
        saveError = IllegalStateException("disco lleno")
        playWholeGame()
        compose.onNodeWithText("4 aciertos").assertIsDisplayed()
        compose.onNodeWithText("No se ha podido guardar tu progreso").assertIsDisplayed()

        // Si vuelve a fallar, el aviso sigue.
        compose.onNodeWithText("Reintentar").performClick()
        compose.onNodeWithText("No se ha podido guardar tu progreso").assertIsDisplayed()

        saveError = null
        compose.onNodeWithText("Reintentar").performClick()

        compose.onNodeWithText("No se ha podido guardar tu progreso").assertDoesNotExist()
        assertEquals(4, words.savedReviews.size)
    }

    @Test
    fun `con dos traducciones iguales no se puede jugar, y Añadir palabras abre el formulario en Vocabulario`() {
        openPractice("uno", "Uno", "dos", "tres")
        compose.onNodeWithText("Supervivencia").assertIsNotEnabled()

        compose.onNodeWithText("Añadir palabras").performClick()

        compose.onNode(hasText("Nueva palabra") and hasAnyAncestor(isDialog())).assertIsDisplayed()
        compose.onNodeWithText("Vocabulario").assertIsSelected()
    }

    @Test
    fun `G8 y G8b en Contrarreloj el tiempo corre en segundo plano, y si se acaba se ve el resumen al volver`() {
        openPractice(*translations, sameTerm = false)
        compose.onNodeWithText("Contrarreloj").performClick()
        compose.onNodeWithText("15 s").assertIsDisplayed()
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(6))

        leaveAndReturn(Duration.ofSeconds(4))
        compose.onNodeWithText("Término de uno").assertIsDisplayed()
        compose.onNodeWithText("¿Te rindes?").assertDoesNotExist()

        leaveAndReturn(Duration.ofSeconds(8))
        compose.onNodeWithText("0 aciertos").assertIsDisplayed()
        compose.onNodeWithText("1 fallo").assertIsDisplayed()
        assertEquals(listOf(Rating.AGAIN), words.savedReviews.map { it.rating })
    }

    /** Sale de la app y vuelve, con el dispositivo en reposo mientras tanto. */
    private fun leaveAndReturn(away: Duration) {
        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        ShadowSystemClock.simulateDeepSleep(away)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()
    }

    private fun playWholeGame() {
        openPractice(*translations, sameTerm = false)
        compose.onNodeWithText("Supervivencia").performClick()
        translations.forEach { translation ->
            compose.onNodeWithText(translation).performClick()
            passFeedback()
        }
    }

    /** Atrás, "Rendirse" sin haber respondido nada y "Volver" en el resumen. */
    private fun surrenderWithBack() {
        Espresso.pressBack()
        compose.onNodeWithText("¿Te rindes?").assertIsDisplayed()
        compose.onNodeWithText("Rendirse").performClick()
        compose.onNodeWithText("0 aciertos").assertIsDisplayed()
        compose.onNodeWithText("0 fallos").assertIsDisplayed()
        compose.onNodeWithText("Volver").performClick()
    }

    /** Deja pasar los 800 ms del resultado. */
    private fun passFeedback() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(900))
        compose.waitForIdle()
    }

    private fun openPractice(
        vararg translations: String,
        sameTerm: Boolean = true,
    ) {
        runBlocking {
            translations.forEachIndexed { index, translation ->
                val term = if (sameTerm) "Umweg" else "Término de $translation"
                words.addWord("guest", newWord("$index", "de", term, translation, null, spanish, Instant.EPOCH.plusSeconds(index.toLong())))
            }
        }
        val observeStatus = ObservePracticeStatus(accounts, languages, words, clock, reporter)
        val practice = PracticeViewModel(observeStatus, GameConfig())
        val list = vocabularyViewModel(accounts, languages, words, reporter)
        val deleteWord = DeleteWord(accounts, words, clock, reporter)
        val addWord = AddWord(accounts, languages, words, { spanish }, { UUID.randomUUID().toString() }, clock, reporter)
        val updateWord = UpdateWord(accounts, words, { spanish }, clock, reporter)
        val getWord = GetWord(accounts, words, reporter)
        val translateWord =
            TranslateWord(accounts, languages, FakeTranslator(), FakeTranslator(), FakeConnectivity(), { spanish }, reporter)
        val startGame =
            StartGame(
                accounts,
                languages,
                gameWords,
                FsrsScheduler(),
                SrsConfig(),
                QuestionFactory(Random(seed = 1)) { UUID.randomUUID().toString() },
                clock,
                reporter,
                Dispatchers.Unconfined,
            )
        val finishGame = FinishGame(gameWords, FsrsScheduler(), reporter)
        compose.setContent {
            AppTheme {
                val backStacks = rememberMainBackStacks()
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
                                viewModel {
                                    WordFormViewModel(
                                        wordId,
                                        addWord,
                                        updateWord,
                                        getWord,
                                        deleteWord,
                                        translateWord,
                                        createSavedStateHandle(),
                                    )
                                }
                            },
                            practiceViewModel = { practice },
                            gameViewModel = { mode ->
                                viewModel {
                                    GameViewModel(
                                        mode,
                                        startGame,
                                        finishGame,
                                        observeStatus,
                                        getWord,
                                        GameEngine(GameConfig()),
                                        GameConfig(),
                                        clock,
                                        SystemClock::elapsedRealtime,
                                        CoroutineScope(Dispatchers.Unconfined),
                                        createSavedStateHandle(),
                                    )
                                }
                            },
                        )
                    },
                )
            }
        }
        compose.onNodeWithText("Práctica").performClick()
    }
}
