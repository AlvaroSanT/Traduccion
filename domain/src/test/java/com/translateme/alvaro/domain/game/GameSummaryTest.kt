package com.translateme.alvaro.domain.game

import com.translateme.alvaro.domain.srs.Rating
import com.translateme.alvaro.domain.srs.Rating.AGAIN
import com.translateme.alvaro.domain.srs.Rating.GOOD
import com.translateme.alvaro.domain.vocabulary.newWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.Locale

class GameSummaryTest {
    @Test
    fun `G12 con 5 aciertos y 2 fallos separa las 7 palabras, cada grupo en el orden de la partida`() {
        val summary = finished(GOOD, AGAIN, GOOD, GOOD, AGAIN, GOOD, GOOD).summary(ownerId = "guest")

        assertEquals(listOf("término 2", "término 5"), summary.failed.map { it.term })
        assertEquals(listOf("término 1", "término 3", "término 4", "término 6", "término 7"), summary.correct.map { it.term })
    }

    @Test
    fun `cada fila lleva la palabra, el resultado, el propietario y si esta en mi vocabulario`() {
        val summary = finished(GOOD, AGAIN).summary(ownerId = "guest")

        val correct = SummaryWordItem("término 1", "traducción 1", "de", isCorrect = true, ownerId = "guest", isInMyVocabulary = true)
        val failed = SummaryWordItem("término 2", "traducción 2", "de", isCorrect = false, ownerId = "guest", isInMyVocabulary = true)
        assertEquals(listOf(correct), summary.correct)
        assertEquals(listOf(failed), summary.failed)
    }

    @Test
    fun `solo se ha completado el vocabulario si se ha agotado la cola`() {
        EndReason.entries.forEach { reason ->
            val summary = finished(GOOD, reason = reason).summary(ownerId = "guest")

            assertEquals("$reason", reason == EndReason.QUEUE_EXHAUSTED, summary.isVocabularyCompleted)
        }
    }

    @Test
    fun `sin respuestas no hay palabras`() {
        val summary = finished(reason = EndReason.SURRENDERED).summary(ownerId = "guest")

        assertTrue(summary.correct.isEmpty() && summary.failed.isEmpty())
        assertEquals(GameMode.TIME_ATTACK, summary.mode)
    }

    private fun finished(
        vararg ratings: Rating,
        reason: EndReason = EndReason.QUEUE_EXHAUSTED,
    ) = GameState.Finished(
        mode = GameMode.TIME_ATTACK,
        answers = ratings.mapIndexed { index, rating -> Answer(question(index + 1), rating, Instant.EPOCH) },
        reason = reason,
    )

    private fun question(number: Int) =
        Question(
            number = number,
            word =
                newWord("$number", "de", "término $number", "traducción $number", null, Locale.forLanguageTag("es"), Instant.EPOCH),
            options = listOf("traducción $number", "a", "b", "c"),
            correctIndex = 0,
            reviewId = "repaso-$number",
        )
}
