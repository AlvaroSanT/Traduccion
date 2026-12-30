package com.translateme.alvaro.feature.game

import androidx.lifecycle.SavedStateHandle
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
import com.translateme.alvaro.domain.practice.ObservePracticeStatus
import com.translateme.alvaro.domain.practice.StartGame
import com.translateme.alvaro.domain.srs.FsrsScheduler
import com.translateme.alvaro.domain.srs.QueueCandidate
import com.translateme.alvaro.domain.srs.Rating
import com.translateme.alvaro.domain.srs.ReviewLog
import com.translateme.alvaro.domain.srs.SrsConfig
import com.translateme.alvaro.domain.srs.SrsState
import com.translateme.alvaro.domain.vocabulary.FakeVocabularyRepository
import com.translateme.alvaro.domain.vocabulary.GetWord
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import com.translateme.alvaro.domain.vocabulary.Word
import com.translateme.alvaro.domain.vocabulary.newWord
import kotlinx.collections.immutable.persistentListOf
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
import java.time.ZoneId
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

    /** Lo que el dispositivo ha pasado en reposo: el reloj sigue, pero `delay` no lo cuenta. */
    private var sleptMillis = 0L
    private val TestScope.elapsed get() = testScheduler.currentTime + sleptMillis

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

            assertEquals(false, viewModel.finished.saveFailed)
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

            assertEquals(false, viewModel.finished.saveFailed)
            assertEquals(3, words.savedReviews.size)
        }

    @Test
    fun `G5 un fallo con una vida se ve 800 ms sin vidas y despues sale el resumen`() =
        runTest {
            givenWords(6)
            val viewModel = viewModel()
            repeat(2) { answerAndPass(viewModel, isCorrect = false) }
            assertEquals(GameStatusUi.Lives(remaining = 1, total = 3), viewModel.playing.status)

            viewModel.answer(viewModel.correctIndex + 1)
            pass(FEEDBACK_MILLIS - 1)

            assertEquals(3, viewModel.playing.question.number)
            assertEquals(GameStatusUi.Lives(remaining = 0, total = 3), viewModel.playing.status)
            pass(1)
            assertEquals(3, viewModel.finished.summary.failed.size)
        }

    @Test
    fun `G10 con 6 palabras y sin fallos termina con 3 vidas y el vocabulario completado`() =
        runTest {
            givenWords(6)
            val viewModel = viewModel()
            repeat(5) { answerAndPass(viewModel, isCorrect = true) }

            viewModel.answer(viewModel.correctIndex)

            assertEquals(6, viewModel.playing.question.number)
            assertEquals(GameStatusUi.Lives(remaining = 3, total = 3), viewModel.playing.status)
            pass(FEEDBACK_MILLIS)
            assertEquals(6, viewModel.finished.summary.correct.size)
            assertEquals(true, viewModel.finished.summary.isVocabularyCompleted)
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

            assertEquals(false, viewModel.finished.saveFailed)
            assertEquals(listOf(Rating.AGAIN, Rating.AGAIN), words.savedReviews.map { it.rating })
        }

    @Test
    fun `G6 un acierto con 4 s deja 7 s, lo dice con +3 s y el tiempo no baja durante el resultado`() =
        runTest {
            givenWords(5)
            val viewModel = viewModel(mode = GameMode.TIME_ATTACK)
            pass(11_000)

            viewModel.answer(viewModel.correctIndex)

            assertEquals(3, viewModel.playing.feedback?.bonusSeconds)
            assertEquals(GameClock.Paused(7_000), viewModel.clock)
            pass(FEEDBACK_MILLIS - 1)
            assertEquals(GameClock.Paused(7_000), viewModel.clock)
            pass(1)
            assertEquals(GameClock.Running(testScheduler.currentTime + 7_000), viewModel.clock)
            assertEquals(null, viewModel.playing.feedback)
        }

    @Test
    fun `ni un fallo en Contrarreloj ni un acierto en Supervivencia suman tiempo`() =
        runTest {
            givenWords(5)
            val timeAttack = viewModel(mode = GameMode.TIME_ATTACK)
            timeAttack.answer(timeAttack.correctIndex + 1)
            val survival = viewModel()
            survival.answer(survival.correctIndex)

            assertEquals(null, checkNotNull(timeAttack.playing.feedback).bonusSeconds)
            assertEquals(null, checkNotNull(survival.playing.feedback).bonusSeconds)
        }

    @Test
    fun `G8 al volver a los 4 s con 9 s restantes quedan 5 s, y se acaban a los 5 s`() =
        runTest {
            givenWords(5)
            val viewModel = viewModel(mode = GameMode.TIME_ATTACK)
            pass(6_000)

            returnAfterSleeping(viewModel, 4_000)

            assertEquals(GameClock.Running(elapsed + 5_000), viewModel.clock)
            assertEquals(false, viewModel.playing.isSurrenderDialogVisible)
            pass(4_999)
            assertEquals(null, viewModel.playing.feedback)
            pass(1)
            assertEquals(null, checkNotNull(viewModel.playing.feedback).selectedIndex)
        }

    @Test
    fun `G8b al volver a los 12 s con 9 s restantes, la pregunta es un fallo y se ve el resumen`() =
        runTest {
            givenWords(5)
            var saves = 0
            val viewModel = viewModel(repository(onSave = { saves++ }), GameMode.TIME_ATTACK)
            pass(6_000)

            returnAfterSleeping(viewModel, 12_000)

            assertEquals(
                listOf("término 1"),
                viewModel.finished.summary.failed
                    .map { it.term },
            )
            assertEquals(listOf(Rating.AGAIN), words.savedReviews.map { it.rating })
            assertEquals(listOf(now.plusSeconds(15)), words.savedReviews.map { it.reviewedAt })

            // Volver otra vez, ya en el resumen, no guarda de nuevo.
            returnAfterSleeping(viewModel, 1_000)
            assertEquals(1, saves)
        }

    @Test
    fun `volver en Supervivencia no cambia nada`() =
        runTest {
            givenWords(5)
            val viewModel = viewModel()
            val state = viewModel.uiState.value

            returnAfterSleeping(viewModel, 60_000)

            assertEquals(state, viewModel.uiState.value)
        }

    @Test
    fun `G11 la ultima palabra termina la partida aunque queden 20 s`() =
        runTest {
            givenWords(4)
            val viewModel = viewModel(mode = GameMode.TIME_ATTACK)
            repeat(3) { answerAndPass(viewModel, isCorrect = true) }
            pass(4_000)
            assertEquals(GameClock.Running(elapsed + 20_000), viewModel.clock)

            answerAndPass(viewModel, isCorrect = true)

            assertEquals(4, viewModel.finished.summary.correct.size)
            assertEquals(true, viewModel.finished.summary.isVocabularyCompleted)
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

            assertEquals(true, viewModel.finished.saveFailed)
        }

    @Test
    fun `G12 el resumen lista las 7 palabras, 2 falladas y 5 acertadas, con su propietario`() =
        runTest {
            givenWords(7)
            val viewModel = viewModel()

            listOf(true, false, true, true, false, true, true).forEach { answerAndPass(viewModel, isCorrect = it) }

            val summary = viewModel.finished.summary
            assertEquals(GameMode.SURVIVAL, summary.mode)
            assertEquals(listOf("término 2", "término 5"), summary.failed.map { it.term })
            assertEquals(listOf("traducción 2", "traducción 5"), summary.failed.map { it.translation })
            assertEquals(listOf("término 1", "término 3", "término 4", "término 6", "término 7"), summary.correct.map { it.term })
            assertEquals(true, (summary.failed + summary.correct).all { it.ownerId == "guest" && it.isInMyVocabulary })
            assertEquals(true, summary.isVocabularyCompleted)
        }

    @Test
    fun `sin vidas, el resumen no dice que se ha repasado todo`() =
        runTest {
            givenWords(6)
            val viewModel = viewModel()

            repeat(3) { answerAndPass(viewModel, isCorrect = false) }

            assertEquals(false, viewModel.finished.summary.isVocabularyCompleted)
        }

    @Test
    fun `reintentar guarda los repasos y quita el aviso`() =
        runTest {
            givenWords(4)
            var isBroken = true
            val viewModel = viewModel(repository(onSave = { check(!isBroken) }))
            repeat(4) { answerAndPass(viewModel, isCorrect = true) }

            viewModel.onEvent(GameEvent.RetrySaveClicked)
            assertEquals(true, viewModel.finished.saveFailed)
            assertEquals(emptyList<ReviewLog>(), words.savedReviews)

            isBroken = false
            viewModel.onEvent(GameEvent.RetrySaveClicked)
            assertEquals(false, viewModel.finished.saveFailed)
            assertEquals(4, words.savedReviews.size)

            viewModel.onEvent(GameEvent.RetrySaveClicked)
            assertEquals(4, words.savedReviews.size)
        }

    @Test
    fun `mientras se reintenta no hay aviso y otro toque no guarda dos veces`() =
        runTest {
            givenWords(4)
            val disk = CompletableDeferred<Unit>()
            var saves = 0
            val saving =
                repository(
                    onSave = {
                        check(++saves > 1)
                        disk.await()
                    },
                )
            val viewModel = viewModel(saving)
            repeat(4) { answerAndPass(viewModel, isCorrect = true) }

            repeat(2) { viewModel.onEvent(GameEvent.RetrySaveClicked) }

            assertEquals(false, viewModel.finished.saveFailed)
            disk.complete(Unit)
            runCurrent()
            assertEquals(2, saves)
            assertEquals(false, viewModel.finished.saveFailed)
        }

    @Test
    fun `jugar otra vez empieza otra partida del mismo modo, con sus propios repasos`() =
        runTest {
            givenWords(4)
            val viewModel = viewModel(mode = GameMode.TIME_ATTACK)
            repeat(4) { answerAndPass(viewModel, isCorrect = true) }

            viewModel.onEvent(GameEvent.PlayAgainClicked)

            assertEquals(1, viewModel.playing.question.number)
            assertEquals(0, viewModel.playing.score)
            assertEquals(GameStatusUi.Time(GameClock.Running(testScheduler.currentTime + 15_000), 15_000), viewModel.playing.status)
            repeat(4) { answerAndPass(viewModel, isCorrect = false) }
            assertEquals(4, viewModel.finished.summary.failed.size)
            assertEquals(8, words.savedReviews.size)
        }

    @Test
    fun `si dejan de quedar palabras suficientes, no se puede jugar otra vez`() =
        runTest {
            givenWords(4)
            val viewModel = viewModel()
            repeat(4) { answerAndPass(viewModel, isCorrect = true) }
            assertEquals(true, viewModel.finished.canPlayAgain)

            words.deleteWord("1")
            runCurrent()

            assertEquals(false, viewModel.finished.canPlayAgain)
            viewModel.onEvent(GameEvent.PlayAgainClicked)
            assertEquals(4, viewModel.finished.summary.correct.size)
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

    @Test
    fun `la bandera abre el dialogo y Seguir jugando lo cierra, con la misma pregunta`() =
        runTest {
            givenWords(5)
            val viewModel = viewModel()
            val state = viewModel.playing

            viewModel.onEvent(GameEvent.SurrenderClicked)
            assertEquals(state.copy(isSurrenderDialogVisible = true), viewModel.uiState.value)

            viewModel.onEvent(GameEvent.SurrenderDismissed)
            assertEquals(state, viewModel.uiState.value)
            assertEquals(emptyList<ReviewLog>(), words.savedReviews)
        }

    @Test
    fun `al rendirse con 3 aciertos y 1 fallo el resumen lleva esas 4 palabras y se guardan una vez`() =
        runTest {
            givenWords(6)
            var saves = 0
            val viewModel = viewModel(repository(onSave = { saves++ }))
            listOf(true, false, true, true).forEach { answerAndPass(viewModel, isCorrect = it) }

            viewModel.surrender()
            viewModel.onEvent(GameEvent.SurrenderConfirmed)

            val summary = viewModel.finished.summary
            assertEquals(listOf("término 1", "término 3", "término 4"), summary.correct.map { it.term })
            assertEquals(listOf("término 2"), summary.failed.map { it.term })
            assertEquals(false, summary.isVocabularyCompleted)
            pass(10_000)
            assertEquals(1, saves)
            assertEquals(listOf("1", "2", "3", "4"), words.savedReviews.map { it.wordId })
            assertEquals(listOf(Rating.GOOD, Rating.AGAIN, Rating.GOOD, Rating.GOOD), words.savedReviews.map { it.rating })
        }

    @Test
    fun `al rendirse sin haber respondido nada el resumen esta vacio y no se guarda ningun repaso`() =
        runTest {
            givenWords(5)
            val viewModel = viewModel()

            viewModel.surrender()

            assertEquals(GameSummaryUi(GameMode.SURVIVAL, persistentListOf(), persistentListOf(), false), viewModel.finished.summary)
            assertEquals(false, viewModel.finished.saveFailed)
            assertEquals(emptyList<ReviewLog>(), words.savedReviews)
        }

    @Test
    fun `al rendirse con el resultado en pantalla, esa respuesta cuenta`() =
        runTest {
            givenWords(5)
            val viewModel = viewModel()
            viewModel.answer(viewModel.correctIndex)

            viewModel.surrender()

            assertEquals(
                listOf("término 1"),
                viewModel.finished.summary.correct
                    .map { it.term },
            )
            assertEquals(1, words.savedReviews.size)
        }

    @Test
    fun `el dialogo abierto durante el resultado sigue abierto en la siguiente pregunta`() =
        runTest {
            givenWords(5)
            val viewModel = viewModel()
            viewModel.answer(viewModel.correctIndex)
            viewModel.onEvent(GameEvent.SurrenderClicked)

            pass(FEEDBACK_MILLIS)

            assertEquals(2, viewModel.playing.question.number)
            assertEquals(true, viewModel.playing.isSurrenderDialogVisible)
        }

    @Test
    fun `G16 con el dialogo abierto el tiempo corre, y al llegar a 0 se cierra y la partida termina por tiempo`() =
        runTest {
            givenWords(5)
            val viewModel = viewModel(mode = GameMode.TIME_ATTACK)
            val status = viewModel.playing.status
            pass(5_000)
            viewModel.onEvent(GameEvent.SurrenderClicked)
            assertEquals(status, viewModel.playing.status)

            pass(9_999)
            assertEquals(true, viewModel.playing.isSurrenderDialogVisible)
            pass(1)
            assertEquals(false, viewModel.playing.isSurrenderDialogVisible)
            assertEquals(null, checkNotNull(viewModel.playing.feedback).selectedIndex)
            pass(FEEDBACK_MILLIS)

            assertEquals(
                listOf("término 1"),
                viewModel.finished.summary.failed
                    .map { it.term },
            )
            assertEquals(listOf(Rating.AGAIN), words.savedReviews.map { it.rating })
        }

    @Test
    fun `si al confirmar ya se habia acabado el tiempo, la pregunta cuenta como fallo`() =
        runTest {
            givenWords(5)
            val viewModel = viewModel(mode = GameMode.TIME_ATTACK)
            viewModel.onEvent(GameEvent.SurrenderClicked)

            // El tiempo ha pasado, pero su aviso todavía no ha llegado.
            advanceTimeBy(15_000)
            viewModel.onEvent(GameEvent.SurrenderConfirmed)

            assertEquals(
                listOf("término 1"),
                viewModel.finished.summary.failed
                    .map { it.term },
            )
        }

    @Test
    fun `cuando la partida ya se ha decidido, la bandera no abre el dialogo`() =
        runTest {
            givenWords(6)
            val viewModel = viewModel()
            repeat(2) { answerAndPass(viewModel, isCorrect = false) }
            viewModel.answer(viewModel.correctIndex + 1)

            viewModel.onEvent(GameEvent.SurrenderClicked)

            assertEquals(false, viewModel.playing.isSurrenderDialogVisible)
            pass(FEEDBACK_MILLIS)
            assertEquals(3, viewModel.finished.summary.failed.size)
        }

    @Test
    fun `mientras se guarda tras rendirse, el dialogo esta cerrado y no vuelve a abrirse`() =
        runTest {
            givenWords(5)
            val disk = CompletableDeferred<Unit>()
            val viewModel = viewModel(repository(onSave = { disk.await() }))
            answerAndPass(viewModel, isCorrect = true)

            viewModel.surrender()
            assertEquals(false, viewModel.playing.isSurrenderDialogVisible)
            viewModel.onEvent(GameEvent.SurrenderClicked)
            assertEquals(false, viewModel.playing.isSurrenderDialogVisible)

            disk.complete(Unit)
            runCurrent()
            assertEquals(1, viewModel.finished.summary.correct.size)
        }

    @Test
    fun `G17 si el proceso muere tras 5 respuestas, la partida se ha interrumpido y no se guarda nada`() =
        runTest {
            givenWords(7)
            val savedState = SavedStateHandle()
            val viewModel = viewModel(savedState = savedState)
            repeat(5) { answerAndPass(viewModel, isCorrect = true) }

            val restored = viewModelAfterDeath(savedState)

            assertEquals(GameUiState.Aborted(AbortReason.INTERRUPTED), restored.uiState.value)
            pass(10_000)
            assertEquals(emptyList<ReviewLog>(), words.savedReviews)
        }

    @Test
    fun `si el proceso muere en el resumen se cierra sin decir que se ha interrumpido`() =
        runTest {
            givenWords(4)
            val savedState = SavedStateHandle()
            val viewModel = viewModel(savedState = savedState)
            repeat(4) { answerAndPass(viewModel, isCorrect = true) }

            val restored = viewModelAfterDeath(savedState)

            assertEquals(GameUiState.Aborted(AbortReason.SUMMARY_CLOSED), restored.uiState.value)
            assertEquals(4, words.savedReviews.size)
        }

    @Test
    fun `si el proceso muere en el resumen sin haber podido guardar, se ha interrumpido`() =
        runTest {
            givenWords(4)
            val savedState = SavedStateHandle()
            val viewModel = viewModel(repository(onSave = { throw IllegalStateException() }), savedState = savedState)
            repeat(4) { answerAndPass(viewModel, isCorrect = true) }

            assertEquals(GameUiState.Aborted(AbortReason.INTERRUPTED), viewModelAfterDeath(savedState).uiState.value)
        }

    @Test
    fun `si el proceso muere en el resumen tras guardar al reintentar, se cierra sin aviso`() =
        runTest {
            givenWords(4)
            var isBroken = true
            val savedState = SavedStateHandle()
            val viewModel = viewModel(repository(onSave = { check(!isBroken) }), savedState = savedState)
            repeat(4) { answerAndPass(viewModel, isCorrect = true) }

            isBroken = false
            viewModel.onEvent(GameEvent.RetrySaveClicked)

            assertEquals(GameUiState.Aborted(AbortReason.SUMMARY_CLOSED), viewModelAfterDeath(savedState).uiState.value)
        }

    @Test
    fun `si el tiempo se acaba en segundo plano y despues muere el proceso, se cierra sin aviso`() =
        runTest {
            givenWords(5)
            val savedState = SavedStateHandle()
            viewModel(mode = GameMode.TIME_ATTACK, savedState = savedState)
            pass(6_000)

            // El sistema lo recoge al salir: lo que cambie después no llega.
            val savedOnStop = savedState.copy()
            pass(10_000)
            assertEquals(1, words.savedReviews.size)

            assertEquals(GameUiState.Aborted(AbortReason.SUMMARY_CLOSED), viewModelAfterDeath(savedOnStop).uiState.value)
        }

    @Test
    fun `los repasos de partidas anteriores no cuentan como guardados de la interrumpida`() =
        runTest {
            givenWords(5)
            val viewModel = viewModel()
            answerAndPass(viewModel, isCorrect = false)
            viewModel.surrender()
            pass(24 * 60 * 60_000)
            val savedState = SavedStateHandle()
            viewModel(savedState = savedState)

            assertEquals(GameUiState.Aborted(AbortReason.INTERRUPTED), viewModelAfterDeath(savedState).uiState.value)
        }

    @Test
    fun `si el proceso muere al jugar otra vez, esa partida se ha interrumpido`() =
        runTest {
            givenWords(4)
            val savedState = SavedStateHandle()
            val viewModel = viewModel(savedState = savedState)
            repeat(4) { answerAndPass(viewModel, isCorrect = true) }
            viewModel.onEvent(GameEvent.PlayAgainClicked)

            assertEquals(GameUiState.Aborted(AbortReason.INTERRUPTED), viewModelAfterDeath(savedState).uiState.value)
        }

    @Test
    fun `si el proceso muere antes de la primera pregunta, la partida empieza`() =
        runTest {
            givenWords(4)
            val savedState = SavedStateHandle()
            viewModel(repository(onRead = { awaitCancellation() }), savedState = savedState)

            assertEquals(1, viewModelAfterDeath(savedState).playing.question.number)
        }

    /** Otro ViewModel con una copia de lo que el sistema ha guardado del primero. */
    private fun TestScope.viewModelAfterDeath(savedState: SavedStateHandle) = viewModel(savedState = savedState.copy())

    private fun SavedStateHandle.copy() = SavedStateHandle(keys().associateWith { get<Any?>(it) })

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
        savedState: SavedStateHandle = SavedStateHandle(),
    ): GameViewModel {
        val accounts = FakeAccountRepository().apply { session.value = guestSession }
        val languages = FakeLanguageRepository().apply { active.value = mapOf("guest" to "de") }
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        // Avanza con el tiempo del test: si no, las palabras no vencerían nunca y Práctica esperaría sin fin.
        val clock =
            object : Clock() {
                override fun getZone(): ZoneId = ZoneOffset.UTC

                override fun withZone(zone: ZoneId): Clock = this

                override fun instant(): Instant = now.plusMillis(elapsed)
            }
        val reporter = FakeErrorReporter()
        var lastId = 0
        val questions = QuestionFactory(Random(seed = 1)) { "repaso-${lastId++}" }
        return GameViewModel(
            mode,
            StartGame(accounts, languages, repository, FsrsScheduler(), SrsConfig(), questions, clock, reporter, dispatcher),
            FinishGame(repository, FsrsScheduler(), reporter),
            ObservePracticeStatus(accounts, languages, repository, clock, reporter),
            GetWord(accounts, repository, reporter),
            GameEngine(GameConfig()),
            GameConfig(),
            clock,
            { elapsed },
            CoroutineScope(dispatcher),
            savedState,
        ).also { store.put("partida", it) }
    }

    private val GameViewModel.playing get() = uiState.value as GameUiState.Playing

    private val GameViewModel.clock get() = (playing.status as GameStatusUi.Time).clock

    private val GameViewModel.finished get() = uiState.value as GameUiState.Finished

    /** La palabra N se traduce por "traducción N". */
    private val GameViewModel.correctIndex
        get() = playing.question.run { options.indexOf(term.replace("término", "traducción")) }

    private fun GameViewModel.answer(index: Int) = onEvent(GameEvent.OptionSelected(playing.question.number, index % 4))

    private fun GameViewModel.surrender() {
        onEvent(GameEvent.SurrenderClicked)
        onEvent(GameEvent.SurrenderConfirmed)
    }

    private fun TestScope.answerAndPass(
        viewModel: GameViewModel,
        isCorrect: Boolean,
    ) {
        viewModel.answer(if (isCorrect) viewModel.correctIndex else viewModel.correctIndex + 1)
        pass(FEEDBACK_MILLIS)
    }

    /** La app pasa a segundo plano con el dispositivo en reposo y vuelve. */
    private fun TestScope.returnAfterSleeping(
        viewModel: GameViewModel,
        millis: Long,
    ) {
        sleptMillis += millis
        viewModel.onEvent(GameEvent.ReturnedToForeground)
        runCurrent()
    }

    private fun TestScope.pass(millis: Long) {
        advanceTimeBy(millis)
        runCurrent()
    }
}
