package com.translateme.alvaro.domain.game

import com.translateme.alvaro.domain.game.GameState.Finished
import com.translateme.alvaro.domain.game.GameState.Playing
import com.translateme.alvaro.domain.srs.Rating
import javax.inject.Inject

/** Las reglas de la partida. No guarda nada: el estado, la acción y la hora llegan de fuera. */
class GameEngine
    @Inject
    constructor(
        private val config: GameConfig,
    ) {
        /** [questions] no puede estar vacía. */
        fun start(
            mode: GameMode,
            questions: List<Question>,
            at: Moment,
        ): Playing {
            require(questions.isNotEmpty()) { "Una partida necesita al menos una pregunta" }
            return Playing(
                mode = mode,
                questions = questions,
                index = 0,
                answers = emptyList(),
                lives = if (mode == GameMode.SURVIVAL) config.survivalLives else null,
                clock =
                    if (mode == GameMode.TIME_ATTACK) {
                        EngineClock.Running(at.elapsed + config.timeAttackDuration.toMillis())
                    } else {
                        null
                    },
                feedback = null,
            )
        }

        fun reduce(
            state: GameState,
            action: GameAction,
        ): GameState =
            when (state) {
                is Finished -> {
                    state
                }

                is Playing -> {
                    when (action) {
                        is GameAction.Answered -> state.timeUp(action.at) ?: state.answer(action)
                        is GameAction.ClockChecked -> state.timeUp(action.at) ?: state
                        is GameAction.FeedbackEnded -> state.endFeedback(action.at)
                        GameAction.Surrendered -> state.finish(state.feedback?.endReason ?: EndReason.SURRENDERED)
                    }
                }
            }

        /** `null` si queda tiempo, si está en pausa o si el modo no tiene. */
        private fun Playing.timeUp(at: Moment): GameState? {
            val deadline = (clock as? EngineClock.Running)?.deadline ?: return null
            val late = at.elapsed - deadline
            if (late < 0) return null
            val timedOut =
                copy(
                    answers = answers + Answer(questions[index], Rating.AGAIN, at.instant.minusMillis(late)),
                    clock = EngineClock.Paused(0),
                    feedback =
                        Feedback(
                            selectedIndex = null,
                            endsAt = deadline + config.feedbackDuration.toMillis(),
                            endReason = EndReason.TIME_UP,
                        ),
                )
            // Tan tarde solo se llega desde segundo plano: ese feedback ya ha pasado.
            return if (late < config.feedbackDuration.toMillis()) timedOut else timedOut.finish(EndReason.TIME_UP)
        }

        private fun Playing.answer(action: GameAction.Answered): Playing {
            val question = questions[index]
            if (feedback != null || action.questionNumber != question.number) return this
            val isCorrect = action.optionIndex == question.correctIndex
            val livesLeft = if (isCorrect) lives else lives?.minus(1)
            return copy(
                answers = answers + Answer(question, if (isCorrect) Rating.GOOD else Rating.AGAIN, action.at.instant),
                lives = livesLeft,
                clock = clock?.pause(action.at, bonus = if (isCorrect) config.timeAttackBonus.toMillis() else 0),
                feedback =
                    Feedback(
                        selectedIndex = action.optionIndex,
                        endsAt = action.at.elapsed + config.feedbackDuration.toMillis(),
                        endReason =
                            when {
                                livesLeft == 0 -> EndReason.NO_LIVES
                                index == questions.lastIndex -> EndReason.QUEUE_EXHAUSTED
                                else -> null
                            },
                    ),
            )
        }

        private fun Playing.endFeedback(at: Moment): GameState {
            if (feedback == null) return this
            if (feedback.endReason != null) return finish(feedback.endReason)
            return copy(index = index + 1, clock = clock?.resume(at), feedback = null)
        }

        private fun Playing.finish(reason: EndReason) = Finished(mode, answers, reason)

        private fun EngineClock.pause(
            at: Moment,
            bonus: Long,
        ): EngineClock =
            when (this) {
                is EngineClock.Running -> EngineClock.Paused(deadline - at.elapsed + bonus)
                is EngineClock.Paused -> this
            }

        private fun EngineClock.resume(at: Moment): EngineClock =
            when (this) {
                is EngineClock.Running -> this
                is EngineClock.Paused -> EngineClock.Running(at.elapsed + remaining)
            }
    }
