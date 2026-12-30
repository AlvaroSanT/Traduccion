package com.translateme.alvaro.feature.game

import androidx.lifecycle.ViewModelStore
import com.translateme.alvaro.MainDispatcherRule
import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.game.GameConfig
import com.translateme.alvaro.domain.game.GameEngine
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.domain.game.QuestionFactory
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import com.translateme.alvaro.domain.practice.FinishGame
import com.translateme.alvaro.domain.practice.StartGame
import com.translateme.alvaro.domain.srs.FsrsScheduler
import com.translateme.alvaro.domain.srs.QueueCandidate
import com.translateme.alvaro.domain.srs.Rating
import com.translateme.alvaro.domain.srs.ReviewLog
import com.translateme.alvaro.domain.srs.SrsConfig
import com.translateme.alvaro.domain.srs.SrsState
import com.translateme.alvaro.domain.vocabulary.FakeVocabularyRepository
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import com.translateme.alvaro.domain.vocabulary.Word
import com.translateme.alvaro.domain.vocabulary.newWord
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import kotlin.random.Random

private const val FEEDBACK_MILLIS = 800L

@OptIn(ExperimentalCoroutinesApi::class)
class GameViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val now = Instant.parse("2026-01-10T10:00:00Z")
    private val words = FakeVocabularyRepository()
    private val store = ViewModelStore()

    @Test
    fun `mientras prepara las preguntas esta cargando`() =
        runTest {
            val viewModel = viewModel(repository(onRead = { awaitCancellation() }))

            assertEquals(GameUiState.Loading, viewModel.uiState.value)
        }

    @Test
    fun `una pregunta de Supervivencia lleva el termino, 4 opciones, las vidas y los aciertos`() =
        runTest {
            givenWords(5)
            val state = viewModel().playing

            assertEquals(1, state.question.number)
            assertEquals("término 1", state.question.term)
            assertEquals("de", state.question.languageCode)
            assertEquals(
                4,
                state.question.options
                    .distinct()
                    .size,
            )
            assertEquals(GameStatusUi.Lives(remaining = 3, total = 3), state.status)
            assertEquals(0, state.score)
            assertEquals(null, state.feedback)
        }

    @Test
    fun `el marcador de Contrarreloj es el instante en que se acaba el tiempo`() =
        runTest {
            givenWords(5)
            val state = viewModel(mode = GameMode.TIME_ATTACK).playing

            assertEquals(GameStatusUi.Time(GameClock.Running(testScheduler.currentTime + 15_000), barMaxMillis = 15_000), state.status)
        }

    @Test
    fun `un acierto se marca 800 ms y pasa a la siguiente`() =
        runTest {
            givenWords(5)
            val viewModel = viewModel()
            val correct = viewModel.correctIndex

            viewModel.answer(correct)

            assertEquals(FeedbackUi(correctIndex = correct, selectedIndex = correct), viewModel.playing.feedback)
            assertEquals(1, viewModel.playing.score)
            pass(FEEDBACK_MILLIS - 1)
            assertEquals(1, viewModel.playing.question.number)
            pass(1)
            assertEquals(2, viewModel.playing.question.number)
            assertEquals(null, viewModel.playing.feedback)
        }

    @Test
    fun `un fallo marca la elegida y la correcta, y resta una vida`() =
        runTest {
            givenWords(5)
            val viewModel = viewModel()
            val correct = viewModel.correctIndex
            val wrong = (correct + 1) % 4

            viewModel.answer(wrong)

            assertEquals(FeedbackUi(correctIndex = correct, selectedIndex = wrong), viewModel.playing.feedback)
            assertEquals(GameStatusUi.Lives(remaining = 2, total = 3), viewModel.playing.status)
            assertEquals(0, viewModel.playing.score)
        }

    @Test
    fun `con el resultado en pantalla, tocar otra opcion no hace nada ni lo alarga`() =
        runTest {
            givenWords(5)
            val viewModel = viewModel()
            viewModel.answer(viewModel.correctIndex + 1)
            val state = viewModel.uiState.value

            pass(500)
            viewModel.answer(viewModel.correctIndex)

            assertEquals(state, viewModel.uiState.value)
            pass(300)
            assertEquals(2, viewModel.playing.question.number)
        }

    @Test
    fun `un toque de la pregunta anterior se ignora`() =
        runTest {
            givenWords(5)
            val viewModel = viewModel()
            answerAndPass(viewModel, isCorrect = true)

            viewModel.onEvent(GameEvent.OptionSelected(questionNumber = 1, index = 0))

            assertEquals(null, viewModel.playing.feedback)
        }

    @Test
    fun `S8 al responder la ultima palabra con vidas restantes, la partida termina y se guarda una vez`() =
        runTest {
            givenWords(4)
            var saves = 0
            val viewModel = viewModel(repository(onSave = { saves++ }))

            listOf(true, false, true).forEach { answerAndPass(viewModel, isCorrect = it) }
            assertEquals(4, viewModel.playing.question.number)
            assertEquals(0, saves)
            answerAndPass(viewModel, isCorrect = true)

            assertEquals(GameUiState.Finished(saveFailed = false), viewModel.uiState.value)
            pass(10_000)
            assertEquals(1, saves)
            assertEquals(listOf("1", "2", "3", "4"), words.savedReviews.map { it.wordId })
            assertEquals(listOf(Rating.GOOD, Rating.AGAIN, Rating.GOOD, Rating.GOOD), words.savedReviews.map { it.rating })
        }

    @Test
    fun `sin vidas, la partida termina tras el resultado`() =
        runTest {
            givenWords(6)
            val viewModel = viewModel()

            repeat(3) { answerAndPass(viewModel, isCorrect = false) }

            assertEquals(GameUiState.Finished(saveFailed = false), viewModel.uiState.value)
            assertEquals(3, words.savedReviews.size)
        }

    @Test
    fun `en Contrarreloj el tiempo se para durante el resultado y la partida termina al acabarse`() =
        runTest {
            givenWords(6)
            val viewModel = viewModel(mode = GameMode.TIME_ATTACK)
            pass(5_000)
            viewModel.answer(viewModel.correctIndex + 1)
            assertEquals(GameClock.Paused(10_000), (viewModel.playing.status as GameStatusUi.Time).clock)
            pass(FEEDBACK_MILLIS)

            pass(9_999)
            assertEquals(null, viewModel.playing.feedback)
            pass(1)
            assertEquals(null, checkNotNull(viewModel.playing.feedback).selectedIndex)
            pass(FEEDBACK_MILLIS)

            assertEquals(GameUiState.Finished(saveFailed = false), viewModel.uiState.value)
            assertEquals(listOf(Rating.AGAIN, Rating.AGAIN), words.savedReviews.map { it.rating })
        }

    @Test
    fun `si ya no hay palabras suficientes no hay partida`() =
        runTest {
            givenWords(3)

            assertEquals(GameUiState.Aborted(AbortReason.NOT_ENOUGH_WORDS), viewModel().uiState.value)
        }

    @Test
    fun `si no se pueden leer las palabras no hay partida`() =
        runTest {
            val failing = repository(onRead = { throw IllegalStateException() })

            assertEquals(GameUiState.Aborted(AbortReason.UNEXPECTED), viewModel(failing).uiState.value)
        }

    @Test
    fun `si falla el guardado la partida termina igual y lo dice`() =
        runTest {
            givenWords(4)
            val viewModel = viewModel(repository(onSave = { throw IllegalStateException() }))

            repeat(4) { answerAndPass(viewModel, isCorrect = true) }

            assertEquals(GameUiState.Finished(saveFailed = true), viewModel.uiState.value)
        }

    @Test
    fun `cerrar la pantalla mientras se guarda no pierde los repasos`() =
        runTest {
            givenWords(4)
            val disk = CompletableDeferred<Unit>()
            val viewModel = viewModel(repository(onSave = { disk.await() }))
            repeat(4) { answerAndPass(viewModel, isCorrect = true) }

            store.clear()
            disk.complete(Unit)
            runCurrent()

            assertEquals(4, words.savedReviews.size)
        }

    @Test
    fun `cerrar una partida a medias no guarda nada`() =
        runTest {
            givenWords(4)
            val viewModel = viewModel()
            answerAndPass(viewModel, isCorrect = true)

            store.clear()
            pass(10_000)

            assertEquals(emptyList<ReviewLog>(), words.savedReviews)
        }

    private suspend fun givenWords(count: Int) =
        (1..count).forEach {
            // Las nuevas salen de la más antigua a la más reciente.
            val createdAt = now.plusSeconds(it.toLong())
            words.addWord("guest", newWord("$it", "de", "término $it", "traducción $it", null, Locale.forLanguageTag("es"), createdAt))
        }

    private fun repository(
        onRead: suspend () -> Unit = {},
        onSave: suspend () -> Unit = {},
    ) = object : VocabularyRepository by words {
        override suspend fun getQueueCandidates(
            userId: String,
            languageCode: String,
        ): List<QueueCandidate> {
            onRead()
            return words.getQueueCandidates(userId, languageCode)
        }

        override suspend fun addReviews(
            userId: String,
            reviews: List<ReviewLog>,
            srsAfter: (Word, List<ReviewLog>) -> SrsState,
        ) {
            onSave()
            words.addReviews(userId, reviews, srsAfter)
        }
    }

    private fun TestScope.viewModel(
        repository: VocabularyRepository = words,
        mode: GameMode = GameMode.SURVIVAL,
    ): GameViewModel {
        val accounts = FakeAccountRepository().apply { session.value = guestSession }
        val languages = FakeLanguageRepository().apply { active.value = mapOf("guest" to "de") }
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val clock = Clock.fixed(now, ZoneOffset.UTC)
        val reporter = FakeErrorReporter()
        var lastId = 0
        val questions = QuestionFactory(Random(seed = 1)) { "repaso-${lastId++}" }
        return GameViewModel(
            mode,
            StartGame(accounts, languages, repository, FsrsScheduler(), SrsConfig(), questions, clock, reporter, dispatcher),
            FinishGame(repository, FsrsScheduler(), reporter),
            GameEngine(GameConfig()),
            GameConfig(),
            clock,
            { testScheduler.currentTime },
            CoroutineScope(dispatcher),
        ).also { store.put("partida", it) }
    }

    private val GameViewModel.playing get() = uiState.value as GameUiState.Playing

    /** La palabra N se traduce por "traducción N". */
    private val GameViewModel.correctIndex
        get() = playing.question.run { options.indexOf(term.replace("término", "traducción")) }

    private fun GameViewModel.answer(index: Int) = onEvent(GameEvent.OptionSelected(playing.question.number, index % 4))

    private fun TestScope.answerAndPass(
        viewModel: GameViewModel,
        isCorrect: Boolean,
    ) {
        viewModel.answer(if (isCorrect) viewModel.correctIndex else viewModel.correctIndex + 1)
        pass(FEEDBACK_MILLIS)
    }

    private fun TestScope.pass(millis: Long) {
        advanceTimeBy(millis)
        runCurrent()
    }
}
