package com.translateme.alvaro.domain.srs

import com.translateme.alvaro.domain.srs.Rating.AGAIN
import com.translateme.alvaro.domain.srs.Rating.GOOD
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

private const val TOLERANCE = 0.0001

class FsrsSchedulerTest {
    private val scheduler = FsrsScheduler()
    private val start = Instant.parse("2026-01-01T08:00:00Z")
    private val newWord = SrsState.new(start)

    private fun at(hours: Double): Instant = start.plusMillis((hours * 3_600_000).toLong())

    /** El estado después de cada respuesta. */
    private fun play(
        vararg reviews: Pair<Double, Rating>,
        scheduler: Scheduler = this.scheduler,
    ): List<SrsState> =
        reviews
            .asSequence()
            .runningFold(newWord) { state, (hours, rating) -> scheduler.review(state, rating, at(hours)) }
            .drop(1)
            .toList()

    private fun goods(
        perDay: Int,
        days: Int,
    ) = play(*Array(perDay * days) { (it / perDay * 24.0 + it % perDay * 3) to GOOD })

    private fun assertStabilities(
        states: List<SrsState>,
        vararg expected: Double,
    ) {
        assertEquals(expected.size, states.size)
        expected.zip(states).forEach { (stability, state) -> assertEquals(stability, state.stability, TOLERANCE) }
    }

    private fun SrsState.interval(): Duration = Duration.between(lastReviewAt, due)

    @Test
    fun `S1 acertar una palabra Nueva la pasa a REVIEW con el repaso en el futuro`() {
        val state = scheduler.review(newWord, GOOD, at(1.0))
        assertEquals(FsrsState.REVIEW, state.fsrsState)
        assertEquals(1, state.reps)
        assertEquals(0, state.lapses)
        assertEquals(at(1.0), state.lastReviewAt)
        assertEquals(Duration.ofDays(2), state.interval())
    }

    @Test
    fun `fallar una palabra Nueva la pasa a LEARNING, toca en 10 minutos y no suma lapses`() {
        val state = scheduler.review(newWord, AGAIN, at(1.0))
        assertEquals(FsrsState.LEARNING, state.fsrsState)
        assertEquals(1, state.reps)
        assertEquals(0, state.lapses)
        assertEquals(Duration.ofMinutes(10), state.interval())
    }

    @Test
    fun `S2 fallar en REVIEW suma un lapse, pasa a RELEARNING y toca en 10 minutos`() {
        val state = play(0.0 to GOOD, 48.0 to AGAIN).last()
        assertEquals(FsrsState.RELEARNING, state.fsrsState)
        assertEquals(1, state.lapses)
        assertEquals(2, state.reps)
        assertEquals(Duration.ofMinutes(10), state.interval())
    }

    @Test
    fun `S11b el segundo acierto del mismo día no cambia nada`() {
        val (first, second) = play(0.0 to GOOD, 3.0 to GOOD)
        assertEquals(first, second)
    }

    @Test
    fun `S11c y V7 acertar 3 veces al día durante una semana es igual que una`() {
        val state = goods(perDay = 3, days = 7).last()
        assertEquals(goods(perDay = 1, days = 7).last(), state)
        assertEquals(28.7656, state.stability, TOLERANCE)
        assertEquals(MasteryLevel.MASTERED, state.masteryLevel(SrsConfig()))
    }

    @Test
    fun `S11d acertar una hora después de fallar devuelve a REVIEW y toca en 1 día o más`() {
        val afterLapse = play(0.0 to GOOD, 48.0 to AGAIN, 49.0 to GOOD).last()
        val afterFirstFailure = play(0.0 to AGAIN, 1.0 to GOOD).last()
        for (state in listOf(afterLapse, afterFirstFailure)) {
            assertEquals(FsrsState.REVIEW, state.fsrsState)
            assertTrue(state.interval() >= Duration.ofDays(1))
        }
    }

    @Test
    fun `V1 aciertos cada vez más separados`() {
        val states = play(0.0 to GOOD, 48.0 to GOOD, 312.0 to GOOD)
        assertStabilities(states, 2.3065, 10.9643, 46.2802)
        assertEquals(listOf(2L, 11L, 46L), states.map { it.interval().toDays() })
    }

    @Test
    fun `V2 tres aciertos al día durante 3 días`() {
        val states = goods(perDay = 3, days = 3)
        assertStabilities(states.chunked(3).map { it.last() }, 2.3065, 7.3153, 11.9910)
        assertEquals(3, states.last().reps)
    }

    @Test
    fun `V3 fallar una palabra Nueva y recuperarla el mismo día`() {
        val states = play(0.0 to AGAIN, 1.0 to GOOD, 2.0 to GOOD, 25.0 to GOOD)
        assertStabilities(states, 0.2120, 0.2467, 0.2467, 2.0215)
        assertEquals(Duration.ofDays(1), states[1].interval())
        assertEquals(states[1], states[2])
    }

    @Test
    fun `V4 fallar en REVIEW el mismo día y recuperarla`() {
        val states = play(0.0 to GOOD, 48.0 to GOOD, 312.0 to GOOD, 314.0 to AGAIN, 315.0 to GOOD).drop(3)
        assertStabilities(states, 2.4898, 2.4898)
        assertEquals(listOf(FsrsState.RELEARNING, FsrsState.REVIEW), states.map { it.fsrsState })
        assertEquals(Duration.ofDays(2), states.last().interval())
        assertEquals(1, states.last().lapses)
    }

    @Test
    fun `V5 fallar dos veces seguidas suma un solo lapse`() {
        val states =
            play(0.0 to GOOD, 48.0 to GOOD, 312.0 to GOOD, 1416.0 to AGAIN, 1417.0 to AGAIN, 1418.0 to GOOD).drop(3)
        assertStabilities(states, 2.9326, 0.9700, 1.0213)
        assertEquals(1, states.last().lapses)
    }

    @Test
    fun `V6 un acierto vuelve a contar a las 12 horas justas`() {
        val states = play(0.0 to GOOD, 11.99 to GOOD, 12.0 to GOOD)
        assertEquals(states[0], states[1])
        assertEquals(5.0392, states[2].stability, TOLERANCE)
        assertEquals(2, states[2].reps)
    }

    @Test
    fun `coincide con py-fsrs en repasos separados por días enteros`() {
        val file = javaClass.getResourceAsStream("/srs/py-fsrs-6.3.4.csv")
        assertNotNull(file)
        val rows =
            file!!
                .bufferedReader()
                .readLines()
                .filterNot { it.startsWith("#") }
                .map { it.split(",") }
        assertEquals(1200, rows.size)
        for ((sequence, steps) in rows.groupBy { it[0] }) {
            var state = newWord
            var now = start
            steps.forEachIndexed { index, (_, days, rating, stability, difficulty) ->
                val step = "secuencia $sequence, repaso ${index + 1}"
                now = now.plus(Duration.ofDays(days.toLong()))
                state = scheduler.review(state, Rating.valueOf(rating), now)
                assertEquals(step, stability.toDouble(), state.stability, TOLERANCE)
                assertEquals(step, difficulty.toDouble(), state.difficulty, TOLERANCE)
                assertEquals(step, FsrsState.valueOf(steps[index][5]), state.fsrsState)
                assertEquals(step, Duration.ofMinutes(steps[index][6].toLong()), state.interval())
            }
        }
    }

    @Test
    fun `retrievability es 0 en una palabra Nueva, 1 al repasarla y 0,9 cuando pasa su estabilidad`() {
        assertEquals(0.0, scheduler.retrievability(newWord, at(5.0)), 0.0)
        val state = play(0.0 to GOOD).last()
        assertEquals(1.0, scheduler.retrievability(state, at(0.0)), TOLERANCE)
        assertEquals(0.9, scheduler.retrievability(state, at(state.stability * 24)), TOLERANCE)
    }

    @Test
    fun `retrievability cuenta los días con decimales`() {
        val state = play(0.0 to GOOD).last()
        assertTrue(scheduler.retrievability(state, at(6.0)) > scheduler.retrievability(state, at(12.0)))
    }

    @Test
    fun `si el reloj retrocede no hay días negativos`() {
        val state = play(10.0 to GOOD).last()
        assertEquals(1.0, scheduler.retrievability(state, at(0.0)), 0.0)
        assertEquals(state, scheduler.review(state, GOOD, at(0.0)))
    }

    @Test
    fun `el paso y la separación mínima salen de la configuración`() {
        val config = SrsConfig(relearningStep = Duration.ofMinutes(5), sameDayWindow = Duration.ofHours(2))
        val states = play(0.0 to GOOD, 3.0 to GOOD, 4.0 to AGAIN, scheduler = FsrsScheduler(config))
        assertEquals(2, states[1].reps)
        assertEquals(Duration.ofMinutes(5), states[2].interval())
    }

    @Test
    fun `la retención objetivo sale de la configuración y solo cambia el intervalo`() {
        val state = play(0.0 to GOOD, 48.0 to GOOD).last()
        val stricter = play(0.0 to GOOD, 48.0 to GOOD, scheduler = FsrsScheduler(SrsConfig(targetRetention = 0.95))).last()
        assertTrue(stricter.interval() < state.interval())
        assertEquals(state, stricter.copy(due = state.due))
    }
}
