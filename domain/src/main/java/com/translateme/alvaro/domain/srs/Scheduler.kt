package com.translateme.alvaro.domain.srs

import java.time.Instant

/** Decide cuándo vuelve a tocar una palabra. */
interface Scheduler {
    /** Devuelve el nuevo estado SRS tras un repaso. Pura y determinista (sin fuzz). */
    fun review(
        state: SrsState,
        rating: Rating,
        reviewedAt: Instant,
    ): SrsState

    /** Probabilidad de recordar la palabra en [at]. Se usa para ordenar el relleno. */
    fun retrievability(
        state: SrsState,
        at: Instant,
    ): Double
}
