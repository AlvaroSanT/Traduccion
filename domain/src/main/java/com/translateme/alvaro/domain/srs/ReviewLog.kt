package com.translateme.alvaro.domain.srs

import com.translateme.alvaro.domain.game.GameMode
import java.time.Instant

/** El registro de un repaso. No cambia nunca: el estado SRS de la palabra sale de todos los suyos. */
data class ReviewLog(
    val id: String,
    val wordId: String,
    val rating: Rating,
    /** Hora de la respuesta, no la de guardarla. */
    val reviewedAt: Instant,
    val gameMode: GameMode,
)

/** El estado de una palabra creada en [createdAt] tras todos sus repasos, lleguen en el orden que lleguen. */
fun Scheduler.replay(
    createdAt: Instant,
    reviews: List<ReviewLog>,
): SrsState =
    reviews
        .sortedWith(compareBy({ it.reviewedAt }, { it.id }))
        .fold(SrsState.new(createdAt)) { state, it -> review(state, it.rating, it.reviewedAt) }
