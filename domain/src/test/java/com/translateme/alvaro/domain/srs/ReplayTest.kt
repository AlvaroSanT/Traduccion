package com.translateme.alvaro.domain.srs

import com.translateme.alvaro.domain.game.GameMode
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant

class ReplayTest {
    private val scheduler = FsrsScheduler()
    private val createdAt = Instant.parse("2026-01-01T10:00:00Z")

    private fun review(
        id: String,
        rating: Rating,
        afterHours: Long,
    ) = ReviewLog(id, "palabra", rating, createdAt + Duration.ofHours(afterHours), GameMode.SURVIVAL)

    @Test
    fun `sin repasos la palabra es Nueva`() {
        assertEquals(SrsState.new(createdAt), scheduler.replay(createdAt, emptyList()))
    }

    @Test
    fun `D1 recalcular todos los repasos da lo mismo que aplicarlos uno a uno, en cualquier orden`() {
        val reviews =
            listOf(
                review("d", Rating.GOOD, 1),
                review("c", Rating.GOOD, 49),
                review("b", Rating.AGAIN, 313),
                review("a", Rating.GOOD, 314),
            )
        val oneByOne =
            reviews.fold(SrsState.new(createdAt)) { state, it -> scheduler.review(state, it.rating, it.reviewedAt) }

        assertEquals(oneByOne, scheduler.replay(createdAt, reviews))
        assertEquals(oneByOne, scheduler.replay(createdAt, reviews.reversed()))
    }

    @Test
    fun `dos repasos a la misma hora se aplican por id`() {
        val fail = review("1", Rating.AGAIN, 1)
        val success = review("2", Rating.GOOD, 1)

        // Primero el fallo y después el acierto: si fuera al revés acabaría en RELEARNING.
        assertEquals(FsrsState.REVIEW, scheduler.replay(createdAt, listOf(success, fail)).fsrsState)
    }
}
