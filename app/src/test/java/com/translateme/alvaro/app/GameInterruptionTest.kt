package com.translateme.alvaro.app

import android.os.Bundle
import android.os.Looper
import android.os.Parcel
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.translateme.alvaro.IdleMainLooperRule
import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.game.GameConfig
import com.translateme.alvaro.domain.game.GameEngine
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.domain.game.QuestionFactory
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import com.translateme.alvaro.domain.practice.FinishGame
import com.translateme.alvaro.domain.practice.ObservePracticeStatus
import com.translateme.alvaro.domain.practice.StartGame
import com.translateme.alvaro.domain.srs.FsrsScheduler
import com.translateme.alvaro.domain.srs.ReviewLog
import com.translateme.alvaro.domain.srs.SrsConfig
import com.translateme.alvaro.domain.vocabulary.FakeVocabularyRepository
import com.translateme.alvaro.domain.vocabulary.GetWord
import com.translateme.alvaro.domain.vocabulary.newWord
import com.translateme.alvaro.feature.game.GameViewModel
import com.translateme.alvaro.feature.practice.PracticeViewModel
import com.translateme.alvaro.ui.theme.AppTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.util.Locale
import java.util.UUID
import kotlin.random.Random

private const val PHONE = "es-rES-w411dp-h891dp-hdpi"
private const val PHONE_LANDSCAPE = "es-rES-w891dp-h411dp-land-hdpi"
private const val INTERRUPTED = "La partida se ha interrumpido y no se ha guardado"
private val TRANSLATIONS = listOf("uno", "dos", "tres", "cuatro", "cinco", "seis", "siete")

/** Girar, salir y la muerte del proceso en mitad de una partida, con la navegación de verdad. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class GameInterruptionTest {
    @get:Rule(order = 0)
    val idleMainLooper = IdleMainLooperRule()

    @get:Rule(order = 1)
    val compose = createEmptyComposeRule()

    private lateinit var controller: ActivityController<GameActivity>

    @Before
    fun openPractice() {
        GameActivity.data = GameData()
        controller = Robolectric.buildActivity(GameActivity::class.java).setup()
        compose.onNodeWithText("Práctica").performClick()
    }

    @After
    fun close() {
        controller.pause().stop().destroy()
    }

    @Test
    fun `G7 al girar con 9 s restantes siguen la pregunta, el orden de las opciones y los 9 s`() {
        compose.onNodeWithText("Contrarreloj").performClick()
        // El tiempo empieza a correr cuando se abre la partida.
        compose.onNodeWithText("15 s").assertIsDisplayed()
        // La regla de Compose para las animaciones sin fin, y con ellas el marcador: los 9 s se leen al girar.
        pass(Duration.ofSeconds(6))
        compose.onNodeWithText("Término de uno").assertIsDisplayed()
        val options = shownOptions()
        assertEquals(4, options.size)

        listOf(PHONE_LANDSCAPE, PHONE).forEach { qualifiers ->
            RuntimeEnvironment.setQualifiers(qualifiers)
            controller.recreate()

            compose.onNodeWithText("9 s").assertIsDisplayed()
            compose.onNodeWithText("Término de uno").assertIsDisplayed()
            assertEquals(options, shownOptions())
        }
    }

    @Test
    fun `al salir y volver, Supervivencia sigue donde estaba`() {
        compose.onNodeWithText("Supervivencia").performClick()
        answer("uno")
        val options = shownOptions()

        controller.pause().stop()
        pass(Duration.ofMinutes(10))
        controller.start().resume()

        compose.onNodeWithText("Término de dos").assertIsDisplayed()
        compose.onNodeWithContentDescription("3 de 3 vidas").assertIsDisplayed()
        compose.onNodeWithContentDescription("1 acierto").assertIsDisplayed()
        assertEquals(options, shownOptions())
    }

    @Test
    fun `G17 si el proceso muere tras 5 respuestas se vuelve a Practica con el aviso, y se puede jugar otra`() {
        compose.onNodeWithText("Supervivencia").performClick()
        TRANSLATIONS.take(5).forEach(::answer)

        killAndRestore()

        compose.onNodeWithText("Práctica").assertIsSelected()
        compose.onNodeWithText(INTERRUPTED).assertIsDisplayed()
        assertEquals(emptyList<ReviewLog>(), GameActivity.data.words.savedReviews)

        compose.onNodeWithText("Supervivencia").performClick()
        compose.onNodeWithText("Término de uno").assertIsDisplayed()
    }

    @Test
    fun `si el proceso muere en el resumen se vuelve a Practica sin aviso, y se puede jugar otra`() {
        compose.onNodeWithText("Supervivencia").performClick()
        answer("uno")
        compose.onNodeWithContentDescription("Rendirse").performClick()
        compose.onNodeWithText("Rendirse").performClick()
        compose.onNodeWithText("1 acierto").assertIsDisplayed()

        killAndRestore()

        compose.onNodeWithText("Práctica").assertIsSelected()
        compose.onNodeWithText(INTERRUPTED).assertDoesNotExist()
        assertEquals(1, GameActivity.data.words.savedReviews.size)

        compose.onNodeWithText("Supervivencia").performClick()
        compose.onNodeWithText("¿Qué significa?").assertIsDisplayed()
    }

    @Test
    fun `si el tiempo se acaba en segundo plano y despues muere el proceso, se vuelve a Practica sin aviso`() {
        compose.onNodeWithText("Contrarreloj").performClick()
        compose.onNodeWithText("15 s").assertIsDisplayed()

        killAndRestore(away = Duration.ofSeconds(20))

        compose.onNodeWithText("Práctica").assertIsSelected()
        compose.onNodeWithText(INTERRUPTED).assertDoesNotExist()
        assertEquals(1, GameActivity.data.words.savedReviews.size)
    }

    /** Las opciones que se ven, de arriba abajo. */
    private fun shownOptions(): List<String> =
        TRANSLATIONS
            .mapNotNull { option ->
                val node = compose.onAllNodes(hasText(option)).fetchSemanticsNodes().singleOrNull()
                node?.let { option to it.boundsInRoot.top }
            }.sortedBy { it.second }
            .map { it.first }

    /** Acierta la palabra y deja pasar los 800 ms del resultado. */
    private fun answer(translation: String) {
        compose.onNodeWithText("Término de $translation").assertIsDisplayed()
        compose.onNodeWithText(translation).performClick()
        pass(Duration.ofMillis(900))
    }

    /** El proceso muere después de [away] en segundo plano. */
    private fun killAndRestore(away: Duration = Duration.ZERO) {
        val state = Bundle()
        controller.pause().stop().saveInstanceState(state)
        val saved = state.written()
        pass(away)
        controller.destroy()
        // Los avisos pendientes están en memoria: el proceso nuevo empieza sin ellos.
        GameActivity.data = GameData(GameActivity.data.words)
        controller = Robolectric.buildActivity(GameActivity::class.java).setup(saved)
        compose.waitForIdle()
    }

    /** Una copia sin nada en común con el proceso que muere, como la que guarda el sistema. */
    private fun Bundle.written(): Bundle {
        val parcel = Parcel.obtain()
        parcel.writeBundle(this)
        parcel.setDataPosition(0)
        return checkNotNull(parcel.readBundle(GameActivity::class.java.classLoader))
    }

    private fun pass(time: Duration) {
        shadowOf(Looper.getMainLooper()).idleFor(time)
        compose.waitForIdle()
    }
}

/** Lo que no es de la `Activity`: sobrevive cuando se recrea. */
class GameData(
    /** Hace de base de datos: también sobrevive a la muerte del proceso. */
    val words: FakeVocabularyRepository = vocabulary(),
) {
    private val accounts = FakeAccountRepository().apply { session.value = guestSession }
    private val languages = FakeLanguageRepository().apply { active.value = mapOf("guest" to "de") }
    private val reporter = FakeErrorReporter()
    private val clock = Clock.systemUTC()
    private val observeStatus = ObservePracticeStatus(accounts, languages, words, clock, reporter)
    val userMessages = UserMessages()

    fun vocabularyViewModel() = vocabularyViewModel(accounts, languages, words, reporter)

    fun practiceViewModel() = PracticeViewModel(observeStatus, GameConfig())

    fun gameViewModel(
        mode: GameMode,
        savedState: SavedStateHandle,
    ): GameViewModel {
        val questions = QuestionFactory(Random(seed = 1)) { UUID.randomUUID().toString() }
        return GameViewModel(
            mode,
            StartGame(accounts, languages, words, FsrsScheduler(), SrsConfig(), questions, clock, reporter, Dispatchers.Unconfined),
            FinishGame(words, FsrsScheduler(), reporter),
            observeStatus,
            GetWord(accounts, words, reporter),
            GameEngine(GameConfig()),
            GameConfig(),
            clock,
            SystemClock::elapsedRealtime,
            CoroutineScope(Dispatchers.Unconfined),
            savedState,
        )
    }

    private companion object {
        fun vocabulary() =
            FakeVocabularyRepository().apply {
                runBlocking {
                    TRANSLATIONS.forEachIndexed { index, translation ->
                        // Las nuevas salen de la más antigua a la más reciente.
                        val createdAt = Instant.EPOCH.plusSeconds(index.toLong())
                        val spanish = Locale.forLanguageTag("es")
                        addWord("guest", newWord("$index", "de", "Término de $translation", translation, null, spanish, createdAt))
                    }
                }
            }
    }
}

class GameActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AppTheme {
                val backStacks = rememberMainBackStacks()
                MainNavigation(
                    data.userMessages,
                    backStacks,
                    entryProvider = { key, snackbarHostState ->
                        mainEntry(
                            key,
                            snackbarHostState,
                            backStacks,
                            data.userMessages,
                            onVocabularyEmptyChange = {},
                            vocabularyViewModel = { viewModel { data.vocabularyViewModel() } },
                            practiceViewModel = { viewModel { data.practiceViewModel() } },
                            gameViewModel = { mode -> viewModel { data.gameViewModel(mode, createSavedStateHandle()) } },
                        )
                    },
                )
            }
        }
    }

    companion object {
        lateinit var data: GameData
    }
}
