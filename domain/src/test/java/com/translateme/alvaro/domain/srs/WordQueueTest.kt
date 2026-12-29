package com.translateme.alvaro.domain.srs

import com.translateme.alvaro.domain.vocabulary.newWord
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.util.Locale

class WordQueueTest {
    private val now = Instant.parse("2026-01-10T12:00:00Z")

    /** La probabilidad de recordar es la estabilidad, para poder elegirla en cada caso. */
    private val scheduler =
        object : Scheduler {
            override fun review(
                state: SrsState,
                rating: Rating,
                reviewedAt: Instant,
            ): SrsState = error("La cola no repasa palabras")

            override fun retrievability(
                state: SrsState,
                at: Instant,
            ): Double {
                assertEquals(now, at)
                return state.stability
            }
        }

    private fun new(
        id: String,
        createdAgo: Duration,
    ) = QueueCandidate(newWord(id, "de", id, id, null, Locale.forLanguageTag("es"), now - createdAgo), lastCorrectAt = null)

    private fun reviewed(
        id: String,
        dueIn: Duration,
        retrievability: Double = 0.9,
        correctAgo: Duration? = null,
        fsrsState: FsrsState = FsrsState.REVIEW,
    ): QueueCandidate {
        val word = new(id, createdAgo = Duration.ofDays(30)).word
        val srs = word.srs.copy(due = now + dueIn, stability = retrievability, fsrsState = fsrsState)
        return QueueCandidate(word.copy(srs = srs), correctAgo?.let { now - it })
    }

    private fun queue(
        candidates: List<QueueCandidate>,
        config: SrsConfig = SrsConfig(),
    ): List<String> = buildWordQueue(candidates, scheduler, config, now).map { it.id }

    /** El orden no puede depender de cómo lleguen las palabras. */
    private fun assertQueue(
        expected: List<String>,
        vararg candidates: QueueCandidate,
        config: SrsConfig = SrsConfig(),
    ) {
        assertEquals(expected, queue(candidates.toList(), config))
        assertEquals(expected, queue(candidates.reversed(), config))
    }

    @Test
    fun `S7 primero las pendientes, después las nuevas y al final el relleno`() {
        assertQueue(
            listOf("A", "B", "C", "D", "F", "E"),
            reviewed("E", dueIn = Duration.ofDays(5), retrievability = 0.95),
            new("D", createdAgo = Duration.ofHours(1)),
            reviewed("B", dueIn = Duration.ofDays(-1)),
            reviewed("F", dueIn = Duration.ofDays(5), retrievability = 0.70),
            reviewed("A", dueIn = Duration.ofDays(-3)),
            new("C", createdAgo = Duration.ofDays(1)),
        )
    }

    @Test
    fun `S7b las acertadas hoy salen después del resto del relleno`() {
        assertQueue(
            listOf("E", "F"),
            reviewed("F", dueIn = Duration.ofDays(5), retrievability = 0.70, correctAgo = Duration.ofHours(2)),
            reviewed("E", dueIn = Duration.ofDays(5), retrievability = 0.95),
        )
    }

    @Test
    fun `las acertadas hoy van de la más antigua a la más reciente`() {
        assertQueue(
            listOf("antigua", "media", "reciente"),
            reviewed("reciente", dueIn = Duration.ofDays(5), retrievability = 0.1, correctAgo = Duration.ofHours(1)),
            reviewed("antigua", dueIn = Duration.ofDays(5), retrievability = 0.9, correctAgo = Duration.ofHours(11)),
            reviewed("media", dueIn = Duration.ofDays(5), retrievability = 0.5, correctAgo = Duration.ofHours(6)),
        )
    }

    @Test
    fun `una palabra acertada hace 12 horas justas ya no es de hoy`() {
        assertQueue(
            listOf("12 h", "sin acertar", "menos de 12 h"),
            reviewed("sin acertar", dueIn = Duration.ofDays(5), retrievability = 0.5),
            reviewed("12 h", dueIn = Duration.ofDays(5), retrievability = 0.2, correctAgo = Duration.ofHours(12)),
            reviewed("menos de 12 h", dueIn = Duration.ofDays(5), retrievability = 0.1, correctAgo = Duration.ofHours(12).minusMillis(1)),
        )
    }

    @Test
    fun `las horas que cuentan como hoy salen de la configuración`() {
        assertQueue(
            listOf("F", "E"),
            reviewed("E", dueIn = Duration.ofDays(5), retrievability = 0.95),
            reviewed("F", dueIn = Duration.ofDays(5), retrievability = 0.70, correctAgo = Duration.ofHours(2)),
            config = SrsConfig(sameDayWindow = Duration.ofHours(1)),
        )
    }

    @Test
    fun `una pendiente acertada hoy sigue siendo pendiente`() {
        assertQueue(
            listOf("pendiente", "nueva"),
            new("nueva", createdAgo = Duration.ofDays(1)),
            reviewed(
                "pendiente",
                dueIn = Duration.ofMinutes(-5),
                correctAgo = Duration.ofHours(1),
                fsrsState = FsrsState.RELEARNING,
            ),
        )
    }

    @Test
    fun `una palabra está pendiente desde el instante en que vence`() {
        assertQueue(
            listOf("vence ahora", "nueva", "vence en 1 ms"),
            reviewed("vence en 1 ms", dueIn = Duration.ofMillis(1), fsrsState = FsrsState.LEARNING),
            new("nueva", createdAgo = Duration.ofDays(1)),
            reviewed("vence ahora", dueIn = Duration.ZERO, fsrsState = FsrsState.LEARNING),
        )
    }

    @Test
    fun `los empates se ordenan por id en los cuatro grupos`() {
        val candidates =
            listOf("2", "1").flatMap { n ->
                listOf(
                    reviewed("d$n", dueIn = Duration.ofDays(5), correctAgo = Duration.ofHours(2)),
                    reviewed("c$n", dueIn = Duration.ofDays(5)),
                    new("b$n", createdAgo = Duration.ofDays(1)),
                    reviewed("a$n", dueIn = Duration.ofDays(-1)),
                )
            }
        assertQueue(listOf("a1", "a2", "b1", "b2", "c1", "c2", "d1", "d2"), *candidates.toTypedArray())
    }

    @Test
    fun `S3 con 10 palabras de todos los grupos, cada una sale una sola vez`() {
        val candidates =
            List(10) { n ->
                when (n % 4) {
                    0 -> reviewed("$n", dueIn = Duration.ofDays(-1), correctAgo = Duration.ofHours(1))
                    1 -> new("$n", createdAgo = Duration.ofDays(1))
                    2 -> reviewed("$n", dueIn = Duration.ofDays(5))
                    else -> reviewed("$n", dueIn = Duration.ofDays(5), correctAgo = Duration.ofHours(1))
                }
            }
        assertEquals(listOf("0", "4", "8", "1", "5", "9", "2", "6", "3", "7"), queue(candidates))
    }

    @Test
    fun `sin palabras la cola está vacía`() = assertQueue(emptyList())
}
