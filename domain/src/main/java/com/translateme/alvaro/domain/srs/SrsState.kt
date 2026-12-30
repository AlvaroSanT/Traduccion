package com.translateme.alvaro.domain.srs

import java.time.Instant

enum class FsrsState { NEW, LEARNING, REVIEW, RELEARNING }

data class SrsState(
    val due: Instant,
    val stability: Double,
    val difficulty: Double,
    val reps: Int,
    val lapses: Int,
    val fsrsState: FsrsState,
    val lastReviewAt: Instant?,
) {
    companion object {
        /** El estado de una palabra sin repasos: toca desde que se crea. */
        fun new(createdAt: Instant) =
            SrsState(
                due = createdAt,
                stability = 0.0,
                difficulty = 0.0,
                reps = 0,
                lapses = 0,
                fsrsState = FsrsState.NEW,
                lastReviewAt = null,
            )
    }
}

/** Si ya toca repasarla. Una palabra nueva no está pendiente: aún no hay nada que repasar. */
fun SrsState.isPending(now: Instant): Boolean = fsrsState != FsrsState.NEW && due <= now
