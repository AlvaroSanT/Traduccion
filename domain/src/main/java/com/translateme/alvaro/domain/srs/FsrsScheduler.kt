package com.translateme.alvaro.domain.srs

import java.time.Duration
import java.time.Instant
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * FSRS-6 con reglas propias para poder jugar varias veces al día. Es un port de
 * [py-fsrs](https://github.com/open-spaced-repetition/py-fsrs), con licencia MIT:
 * el texto está en `resources/licenses/py-fsrs.txt`.
 */
class FsrsScheduler(
    private val config: SrsConfig = SrsConfig(),
) : Scheduler {
    override fun review(
        state: SrsState,
        rating: Rating,
        reviewedAt: Instant,
    ): SrsState {
        val sameDay = state.lastReviewAt?.let { Duration.between(it, reviewedAt) < config.sameDayWindow } ?: false
        // Un acierto repetido el mismo día no cuenta: si no, jugar más haría avanzar menos.
        if (state.fsrsState == FsrsState.REVIEW && rating == Rating.GOOD && sameDay) return state

        val stability = max(nextStability(state, rating, reviewedAt, sameDay), MIN_STABILITY)
        val difficulty =
            if (state.fsrsState == FsrsState.NEW) initialDifficulty(rating.grade) else nextDifficulty(state.difficulty, rating)
        val lapsed = state.fsrsState == FsrsState.REVIEW && rating == Rating.AGAIN
        return SrsState(
            due = reviewedAt + if (rating == Rating.GOOD) interval(stability) else config.relearningStep,
            stability = stability,
            difficulty = difficulty.coerceIn(MIN_DIFFICULTY, MAX_DIFFICULTY),
            reps = state.reps + 1,
            lapses = if (lapsed) state.lapses + 1 else state.lapses,
            fsrsState =
                when {
                    rating == Rating.GOOD -> FsrsState.REVIEW
                    lapsed -> FsrsState.RELEARNING
                    state.fsrsState == FsrsState.NEW -> FsrsState.LEARNING
                    else -> state.fsrsState
                },
            lastReviewAt = reviewedAt,
        )
    }

    override fun retrievability(
        state: SrsState,
        at: Instant,
    ): Double {
        if (state.fsrsState == FsrsState.NEW) return 0.0
        val days = state.lastReviewAt?.let { max(Duration.between(it, at).toMillis() / MILLIS_PER_DAY, 0.0) } ?: 0.0
        return (1 + FACTOR * days / state.stability).pow(DECAY)
    }

    private fun nextStability(
        state: SrsState,
        rating: Rating,
        reviewedAt: Instant,
        sameDay: Boolean,
    ): Double =
        when {
            state.fsrsState == FsrsState.NEW -> W[rating.grade - 1]

            // En REVIEW, aquí solo llega un fallo, y ese usa siempre la fórmula de fallo.
            sameDay && state.fsrsState != FsrsState.REVIEW -> shortTermStability(state.stability, rating)

            rating == Rating.GOOD -> recallStability(state, retrievability(state, reviewedAt))

            else -> forgetStability(state, retrievability(state, reviewedAt))
        }

    private fun recallStability(
        state: SrsState,
        retrievability: Double,
    ): Double {
        val growth =
            exp(W[8]) * (11 - state.difficulty) * state.stability.pow(-W[9]) * (exp((1 - retrievability) * W[10]) - 1)
        return state.stability * (1 + growth)
    }

    private fun forgetStability(
        state: SrsState,
        retrievability: Double,
    ): Double {
        val longTerm =
            W[11] * state.difficulty.pow(-W[12]) * ((state.stability + 1).pow(W[13]) - 1) *
                exp((1 - retrievability) * W[14])
        return min(longTerm, state.stability / exp(W[17] * W[18]))
    }

    private fun shortTermStability(
        stability: Double,
        rating: Rating,
    ): Double {
        val growth = exp(W[17] * (rating.grade - 3 + W[18])) * stability.pow(-W[19])
        return stability * if (rating == Rating.GOOD) max(growth, 1.0) else growth
    }

    private fun initialDifficulty(grade: Int): Double = W[4] - exp(W[5] * (grade - 1)) + 1

    private fun nextDifficulty(
        difficulty: Double,
        rating: Rating,
    ): Double {
        val damped = difficulty + (MAX_DIFFICULTY - difficulty) * (-W[6] * (rating.grade - 3)) / 9
        return W[7] * initialDifficulty(EASY_GRADE) + (1 - W[7]) * damped
    }

    private fun interval(stability: Double): Duration {
        val days = Math.rint(stability / FACTOR * (TARGET_RETENTION.pow(1 / DECAY) - 1))
        return Duration.ofDays(days.coerceIn(1.0, MAX_INTERVAL_DAYS).toLong())
    }

    /** La nota de FSRS, de 1 a 4. La app no usa ni Hard (2) ni Easy (4). */
    private val Rating.grade: Int
        get() =
            when (this) {
                Rating.AGAIN -> 1
                Rating.GOOD -> 3
            }

    private companion object {
        /** Los pesos por defecto de FSRS-6. */
        val W =
            doubleArrayOf(
                0.212,
                1.2931,
                2.3065,
                8.2956,
                6.4133,
                0.8334,
                3.0194,
                0.001,
                1.8722,
                0.1666,
                0.796,
                1.4835,
                0.0614,
                0.2629,
                1.6483,
                0.6014,
                1.8729,
                0.5425,
                0.0912,
                0.0658,
                0.1542,
            )
        val DECAY = -W[20]

        /** Hace que, tras tantos días como la estabilidad, la probabilidad de recordar sea 0,9. */
        val FACTOR = 0.9.pow(1 / DECAY) - 1
        const val TARGET_RETENTION = 0.9
        const val MAX_INTERVAL_DAYS = 36_500.0
        const val MIN_STABILITY = 0.001
        const val MIN_DIFFICULTY = 1.0
        const val MAX_DIFFICULTY = 10.0
        const val EASY_GRADE = 4
        const val MILLIS_PER_DAY = 86_400_000.0
    }
}
