package com.translateme.alvaro.domain.srs

import java.time.Instant

class FsrsScheduler(
    private val config: SrsConfig = SrsConfig(),
) : Scheduler {
    override fun review(
        state: SrsState,
        rating: Rating,
        reviewedAt: Instant,
    ): SrsState = TODO()

    override fun retrievability(
        state: SrsState,
        at: Instant,
    ): Double = TODO()
}
