package com.translateme.alvaro.domain.game

import com.translateme.alvaro.domain.game.GameAction.Answered
import com.translateme.alvaro.domain.game.GameAction.ClockChecked
import com.translateme.alvaro.domain.game.GameAction.FeedbackEnded
import com.translateme.alvaro.domain.game.GameAction.Surrendered
import com.translateme.alvaro.domain.game.GameMode.SURVIVAL
import com.translateme.alvaro.domain.game.GameMode.TIME_ATTACK
import com.translateme.alvaro.domain.srs.Rating.AGAIN
import com.translateme.alvaro.domain.srs.Rating.GOOD
import com.translateme.alvaro.domain.vocabulary.newWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.util.Locale

class GameEngineTest {
    private val engine = GameEngine(GameConfig())

    /** La partida empieza en el milisegundo 0. */
    private fun at(millis: Long) = Moment(elapsed = BOOT + millis, instant = START.plusMillis(millis))

    private fun questions(count: Int): List<Question> =
        List(count) { index ->
            Question(
                number = index + 1,
                word =
                    newWord(
                        id = "word-$index",
                        languageCode = "en",
                        term = "term-$index",
                        translation = "bien",
                        partOfSpeech = null,
                        translationLocale = Locale.forLanguageTag("es"),
                        now = START,
                    ),
                options = listOf("mal 0", "mal 1", "bien", "mal 3"),
                correctIndex = CORRECT,
                reviewId = "review-$index",
            )
        }

    private fun start(
        mode: GameMode,
        questions: Int = 10,
        engine: GameEngine = this.engine,
    ) = engine.start(mode, questions(questions), at(0))

    private fun GameState.then(action: GameAction): GameState = engine.reduce(this, action)

    private fun GameState.playing() = this as GameState.Playing

    private fun GameState.answer(
        option: Int,
        millis: Long,
    ) = then(Answered(playing().run { questions[index].number }, option, at(millis)))

    /** Responde y espera a que acabe el feedback. */
    private fun GameState.answerAndContinue(
        option: Int,
        millis: Long,
    ) = answer(option, millis).then(FeedbackEnded(at(millis + FEEDBACK)))

    private fun GameState.remainingAt(millis: Long): Long =
        when (val clock = playing().clock!!) {
            is EngineClock.Running -> clock.deadline - at(millis).elapsed
            is EngineClock.Paused -> clock.remaining
        }

    private fun GameState.ratings() = answers.map { it.rating }

    @Test
    fun `Supervivencia empieza con 3 vidas y sin reloj`() {
        val questions = questions(2)
        assertEquals(
            GameState.Playing(SURVIVAL, questions, index = 0, answers = emptyList(), lives = 3, clock = null, feedback = null),
            engine.start(SURVIVAL, questions, at(0)),
        )
    }

    @Test
    fun `Contrarreloj empieza con 15 s y sin vidas`() {
        val state = start(TIME_ATTACK)
        assertEquals(EngineClock.Running(at(15_000).elapsed), state.clock)
        assertNull(state.lives)
    }

    @Test
    fun `no se puede empezar sin preguntas`() {
        assertThrows(IllegalArgumentException::class.java) { start(SURVIVAL, questions = 0) }
    }

    @Test
    fun `un acierto se anota con su hora, conserva las vidas y muestra el feedback 800 ms`() {
        val before = start(SURVIVAL)
        assertEquals(
            before.copy(
                answers = listOf(Answer(before.questions[0], GOOD, at(5_000).instant)),
                feedback = Feedback(CORRECT, endsAt = at(5_800).elapsed, endReason = null),
            ),
            before.answer(CORRECT, 5_000),
        )
    }

    @Test
    fun `un fallo en Supervivencia resta una vida y la partida sigue`() {
        val before = start(SURVIVAL)
        assertEquals(
            before.copy(
                answers = listOf(Answer(before.questions[0], AGAIN, at(5_000).instant)),
                lives = 2,
                feedback = Feedback(WRONG, endsAt = at(5_800).elapsed, endReason = null),
            ),
            before.answer(WRONG, 5_000),
        )
    }

    @Test
    fun `al acabar el feedback sale la siguiente pregunta`() {
        val answered = start(SURVIVAL).answer(WRONG, 5_000).playing()
        assertEquals(answered.copy(index = 1, feedback = null), answered.then(FeedbackEnded(at(5_800))))
    }

    @Test
    fun `con el feedback en pantalla no se puede responder otra vez`() {
        val answered = start(SURVIVAL).answer(CORRECT, 5_000)
        assertEquals(answered, answered.answer(WRONG, 5_100))
    }

    @Test
    fun `un toque de la pregunta anterior se ignora`() {
        val second = start(SURVIVAL).answerAndContinue(CORRECT, 5_000)
        assertEquals(second, second.then(Answered(questionNumber = 1, optionIndex = WRONG, at = at(6_000))))
    }

    @Test
    fun `sin feedback, FeedbackEnded no se salta la pregunta`() {
        listOf(start(SURVIVAL), start(TIME_ATTACK)).forEach { assertEquals(it, it.then(FeedbackEnded(at(1_000)))) }
    }

    @Test
    fun `en Supervivencia el tiempo no cuenta`() {
        val state = start(SURVIVAL)
        assertEquals(state, state.then(ClockChecked(at(3_600_000))))
    }

    @Test
    fun `G5 un fallo con 1 vida termina la partida tras el feedback`() {
        val lastLife = start(SURVIVAL).answerAndContinue(WRONG, 1_000).answerAndContinue(WRONG, 3_000)
        assertEquals(1, lastLife.playing().lives)

        val answered = lastLife.answer(WRONG, 5_000)
        assertEquals(0, answered.playing().lives)
        assertEquals(EndReason.NO_LIVES, answered.playing().feedback?.endReason)
        assertEquals(
            GameState.Finished(SURVIVAL, answered.answers, EndReason.NO_LIVES),
            answered.then(FeedbackEnded(at(5_800))),
        )
        assertEquals(listOf(AGAIN, AGAIN, AGAIN), answered.ratings())
    }

    @Test
    fun `G6 un acierto con 4 s deja 7 s, y no bajan durante el feedback`() {
        val answered = start(TIME_ATTACK).answer(CORRECT, 11_000)
        assertEquals(EngineClock.Paused(7_000), answered.playing().clock)
        assertEquals(answered, answered.then(ClockChecked(at(11_700))))

        val next = answered.then(FeedbackEnded(at(11_800)))
        assertEquals(EngineClock.Running(at(18_800).elapsed), next.playing().clock)
    }

    @Test
    fun `un fallo en Contrarreloj no cambia el tiempo`() {
        assertEquals(EngineClock.Paused(4_000), start(TIME_ATTACK).answer(WRONG, 11_000).playing().clock)
    }

    @Test
    fun `el tiempo se puede acumular por encima del inicial`() {
        assertEquals(EngineClock.Paused(17_000), start(TIME_ATTACK).answer(CORRECT, 1_000).playing().clock)
    }

    @Test
    fun `si el feedback acaba tarde, el reloj arranca desde ese momento`() {
        val next = start(TIME_ATTACK).answer(WRONG, 11_000).then(FeedbackEnded(at(20_000)))
        assertEquals(EngineClock.Running(at(24_000).elapsed), next.playing().clock)
    }

    @Test
    fun `G8 al volver a los 4 s con 9 s restantes quedan 5 s`() {
        val state = start(TIME_ATTACK)
        assertEquals(9_000, state.remainingAt(6_000))

        val back = state.then(ClockChecked(at(10_000)))
        assertEquals(state, back)
        assertEquals(5_000, back.remainingAt(10_000))
    }

    @Test
    fun `G8b al volver a los 12 s con 9 s restantes, la pregunta falla y se termina sin feedback`() {
        val state = start(TIME_ATTACK).answerAndContinue(CORRECT, 1_000)
        // Quedaban 17 s al acabar el feedback, en 1,8 s: se acaban en 18,8 s.
        assertEquals(9_000, state.remainingAt(9_800))

        val finished = state.then(ClockChecked(at(21_800))) as GameState.Finished
        assertEquals(EndReason.TIME_UP, finished.reason)
        assertEquals(listOf(GOOD, AGAIN), finished.ratings())
        assertEquals(
            2,
            finished.answers
                .last()
                .question.number,
        )
        assertEquals(at(18_800).instant, finished.answers.last().answeredAt)
    }

    @Test
    fun `al llegar a 0 la pregunta falla, se ve el feedback y termina`() {
        val before = start(TIME_ATTACK)
        val timeUp = before.then(ClockChecked(at(15_000)))
        assertEquals(
            before.copy(
                answers = listOf(Answer(before.questions[0], AGAIN, at(15_000).instant)),
                clock = EngineClock.Paused(0),
                feedback = Feedback(selectedIndex = null, endsAt = at(15_800).elapsed, endReason = EndReason.TIME_UP),
            ),
            timeUp,
        )
        assertEquals(
            GameState.Finished(TIME_ATTACK, timeUp.answers, EndReason.TIME_UP),
            timeUp.then(FeedbackEnded(at(15_800))),
        )
    }

    @Test
    fun `un milisegundo antes de 0 todavía se puede responder`() {
        val state = start(TIME_ATTACK)
        assertEquals(state, state.then(ClockChecked(at(14_999))))
        assertEquals(listOf(GOOD), state.answer(CORRECT, 14_999).ratings())
    }

    @Test
    fun `el feedback del tiempo agotado solo se ve si no han pasado ya sus 800 ms`() {
        val state = start(TIME_ATTACK)
        val inTime = state.then(ClockChecked(at(15_799)))
        assertEquals(at(15_800).elapsed, inTime.playing().feedback?.endsAt)

        val late = state.then(ClockChecked(at(15_800)))
        assertEquals(GameState.Finished(TIME_ATTACK, inTime.answers, EndReason.TIME_UP), late)
    }

    @Test
    fun `D4 responder con el tiempo agotado cuenta como AGAIN, aunque se acierte`() {
        val state = start(TIME_ATTACK)
        listOf(15_000L, 15_300L, 30_000L).forEach { millis ->
            assertEquals(state.then(ClockChecked(at(millis))), state.answer(CORRECT, millis))
        }
        assertEquals(listOf(AGAIN), state.answer(CORRECT, 15_000).ratings())
    }

    @Test
    fun `D5 si coinciden la última vida y la última palabra manda NO_LIVES`() {
        val finished =
            start(SURVIVAL, questions = 3)
                .answerAndContinue(WRONG, 1_000)
                .answerAndContinue(WRONG, 3_000)
                .answerAndContinue(WRONG, 5_000) as GameState.Finished
        assertEquals(EndReason.NO_LIVES, finished.reason)
    }

    @Test
    fun `G10 con 6 palabras y sin fallos termina tras la sexta con 3 vidas`() {
        var state: GameState = start(SURVIVAL, questions = 6)
        repeat(5) { state = state.answerAndContinue(CORRECT, it * 2_000L) }

        val last = state.answer(CORRECT, 10_000)
        assertEquals(3, last.playing().lives)
        assertEquals(EndReason.QUEUE_EXHAUSTED, last.playing().feedback?.endReason)

        val finished = last.then(FeedbackEnded(at(10_800))) as GameState.Finished
        assertEquals(EndReason.QUEUE_EXHAUSTED, finished.reason)
        assertEquals((1..6).toList(), finished.answers.map { it.question.number })
    }

    @Test
    fun `G11 en Contrarreloj, la última palabra termina la partida aunque quede tiempo`() {
        val state = start(TIME_ATTACK, questions = 3).answerAndContinue(CORRECT, 0).answerAndContinue(CORRECT, 800)
        assertEquals(20_000, state.remainingAt(2_600))

        val last = state.answer(CORRECT, 2_600)
        assertEquals(EndReason.QUEUE_EXHAUSTED, last.playing().feedback?.endReason)
        assertEquals(
            GameState.Finished(TIME_ATTACK, last.answers, EndReason.QUEUE_EXHAUSTED),
            last.then(FeedbackEnded(at(3_400))),
        )
    }

    @Test
    fun `quedarse sin tiempo en la última palabra termina por tiempo`() {
        val finished = start(TIME_ATTACK, questions = 1).then(ClockChecked(at(60_000))) as GameState.Finished
        assertEquals(EndReason.TIME_UP, finished.reason)
    }

    @Test
    fun `G15 rendirse tras 3 aciertos y 1 fallo conserva esas 4 respuestas, sin la pregunta en pantalla`() {
        val state =
            start(SURVIVAL)
                .answerAndContinue(CORRECT, 1_000)
                .answerAndContinue(CORRECT, 3_000)
                .answerAndContinue(WRONG, 5_000)
                .answerAndContinue(CORRECT, 7_000)
        val finished = state.then(Surrendered) as GameState.Finished
        assertEquals(EndReason.SURRENDERED, finished.reason)
        assertEquals(listOf(GOOD, GOOD, AGAIN, GOOD), finished.ratings())
        assertEquals(listOf(1, 2, 3, 4), finished.answers.map { it.question.number })
    }

    @Test
    fun `rendirse sin haber respondido nada termina sin respuestas`() {
        assertEquals(
            GameState.Finished(TIME_ATTACK, emptyList(), EndReason.SURRENDERED),
            start(TIME_ATTACK).then(Surrendered),
        )
    }

    @Test
    fun `al rendirse durante el feedback, esa respuesta cuenta`() {
        val finished = start(SURVIVAL).answer(CORRECT, 1_000).then(Surrendered) as GameState.Finished
        assertEquals(EndReason.SURRENDERED, finished.reason)
        assertEquals(listOf(GOOD), finished.ratings())
    }

    @Test
    fun `al rendirse en el feedback que ya terminaba la partida se conserva el motivo`() {
        val lastWord = start(SURVIVAL, questions = 1).answer(CORRECT, 1_000)
        assertEquals(EndReason.QUEUE_EXHAUSTED, (lastWord.then(Surrendered) as GameState.Finished).reason)

        val timeUp = start(TIME_ATTACK).then(ClockChecked(at(15_000)))
        assertEquals(EndReason.TIME_UP, (timeUp.then(Surrendered) as GameState.Finished).reason)
    }

    @Test
    fun `G16 si el tiempo se acaba antes de confirmar la rendición, la pregunta falla y termina por tiempo`() {
        // El diálogo es de la pantalla: el motor no sabe que está abierto y el tiempo sigue corriendo.
        val timeUp = start(TIME_ATTACK).then(ClockChecked(at(15_000)))
        val finished = timeUp.then(FeedbackEnded(at(15_800))) as GameState.Finished
        assertEquals(EndReason.TIME_UP, finished.reason)
        assertEquals(listOf(AGAIN), finished.ratings())
    }

    @Test
    fun `la misma acción sobre el mismo estado da siempre el mismo resultado`() {
        val playing = listOf(start(SURVIVAL), start(TIME_ATTACK))
        val states = playing + playing.map { it.answer(CORRECT, 1_000) } + playing.map { it.then(Surrendered) }
        states.forEach { state ->
            actions(20_000).forEach { action ->
                val copy = if (state is GameState.Playing) state.copy() else state
                val first = engine.reduce(state, action)
                assertEquals(first, engine.reduce(state, action))
                assertEquals(first, GameEngine(GameConfig()).reduce(copy, action))
            }
        }
    }

    @Test
    fun `en una partida terminada se ignora cualquier acción`() {
        EndReason.entries.forEach { reason ->
            val finished = GameState.Finished(TIME_ATTACK, start(TIME_ATTACK).answer(CORRECT, 1_000).answers, reason)
            actions(20_000).forEach { assertEquals(finished, finished.then(it)) }
        }
    }

    @Test
    fun `las vidas, el tiempo, la bonificación y el feedback se configuran`() {
        val custom =
            GameEngine(
                GameConfig(
                    survivalLives = 1,
                    timeAttackDuration = Duration.ofSeconds(30),
                    timeAttackBonus = Duration.ofSeconds(5),
                    feedbackDuration = Duration.ofMillis(200),
                ),
            )
        val survival = start(SURVIVAL, engine = custom)
        val failed = custom.reduce(survival, Answered(1, WRONG, at(1_000))).playing()
        assertEquals(Feedback(WRONG, endsAt = at(1_200).elapsed, endReason = EndReason.NO_LIVES), failed.feedback)

        val timeAttack = start(TIME_ATTACK, engine = custom)
        val correct = custom.reduce(timeAttack, Answered(1, CORRECT, at(10_000))).playing()
        assertEquals(EngineClock.Paused(25_000), correct.clock)
    }

    private fun actions(millis: Long): List<GameAction> =
        listOf(
            Answered(questionNumber = 1, optionIndex = CORRECT, at = at(millis)),
            ClockChecked(at(millis)),
            FeedbackEnded(at(millis)),
            Surrendered,
        )

    private companion object {
        const val BOOT = 1_000_000L
        const val CORRECT = 2
        const val WRONG = 0
        const val FEEDBACK = 800L
        val START: Instant = Instant.parse("2026-01-10T12:00:00Z")
    }
}
