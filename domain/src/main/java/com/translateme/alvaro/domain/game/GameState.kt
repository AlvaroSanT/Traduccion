package com.translateme.alvaro.domain.game

sealed interface GameState {
    val mode: GameMode

    /** Una por pregunta terminada, en orden. */
    val answers: List<Answer>

    data class Playing(
        override val mode: GameMode,
        val questions: List<Question>,
        /** La posición en [questions] de la pregunta en pantalla. */
        val index: Int,
        override val answers: List<Answer>,
        /** `null` si el modo no tiene vidas. */
        val lives: Int?,
        /** `null` si el modo no tiene límite de tiempo. */
        val clock: EngineClock?,
        /** No nulo desde que se responde hasta la siguiente pregunta: mientras tanto no se puede responder. */
        val feedback: Feedback?,
    ) : GameState

    data class Finished(
        override val mode: GameMode,
        override val answers: List<Answer>,
        val reason: EndReason,
    ) : GameState
}

enum class EndReason { NO_LIVES, TIME_UP, QUEUE_EXHAUSTED, SURRENDERED }

/** El tiempo de la partida, en milisegundos. No cuenta ticks: guarda cuándo se acaba. */
sealed interface EngineClock {
    /** [deadline] se compara con [Moment.elapsed]. */
    data class Running(
        val deadline: Long,
    ) : EngineClock

    data class Paused(
        val remaining: Long,
    ) : EngineClock
}

data class Feedback(
    /** `null` si se ha acabado el tiempo. */
    val selectedIndex: Int?,
    /** Se compara con [Moment.elapsed]. */
    val endsAt: Long,
    /** Por qué acaba la partida después de este feedback, o `null` si sigue. */
    val endReason: EndReason?,
)
