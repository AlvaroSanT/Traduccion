package com.translateme.alvaro.domain.game

import java.time.Instant

sealed interface GameAction {
    data class Answered(
        /** El [Question.number] que se veía al tocar, para descartar un toque que llega tarde. */
        val questionNumber: Int,
        val optionIndex: Int,
        val at: Moment,
    ) : GameAction

    /** Al llegar el tiempo a 0 y al volver a primer plano. */
    data class ClockChecked(
        val at: Moment,
    ) : GameAction

    data class FeedbackEnded(
        val at: Moment,
    ) : GameAction

    data object Surrendered : GameAction
}

data class Moment(
    /** Milisegundos de un reloj que nunca retrocede. Mide el tiempo de la partida. */
    val elapsed: Long,
    /** La hora real. Solo sirve para fechar las respuestas. */
    val instant: Instant,
)
