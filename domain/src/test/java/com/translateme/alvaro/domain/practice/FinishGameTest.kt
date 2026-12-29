package com.translateme.alvaro.domain.practice

import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.common.WriteResult
import com.translateme.alvaro.domain.game.Answer
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.domain.game.Question
import com.translateme.alvaro.domain.srs.FsrsScheduler
import com.translateme.alvaro.domain.srs.FsrsState
import com.translateme.alvaro.domain.srs.Rating
import com.translateme.alvaro.domain.srs.ReviewLog
import com.translateme.alvaro.domain.srs.SrsState
import com.translateme.alvaro.domain.vocabulary.FakeVocabularyRepository
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import com.translateme.alvaro.domain.vocabulary.Word
import com.translateme.alvaro.domain.vocabulary.newWord
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException

private const val USER = "ana"

class FinishGameTest {
    private val createdAt = Instant.parse("2026-01-01T10:00:00Z")
    private val gameStart = Instant.parse("2026-01-02T18:00:00Z")
    private val repository = FakeVocabularyRepository()
    private val scheduler = FsrsScheduler()
    private val reporter = FakeErrorReporter()
    private val finishGame = FinishGame(repository, scheduler, reporter)

    @Test
    fun `guarda todos los repasos con la hora de cada respuesta y actualiza el SRS`() =
        runTest {
            val (first, second) = givenWords("1", "2")

            val result = finishGame(USER, GameMode.SURVIVAL, listOf(answer(first, Rating.GOOD, 5), answer(second, Rating.AGAIN, 9)))

            assertEquals(WriteResult.Done, result)
            assertEquals(
                listOf(
                    ReviewLog("repaso-1", "1", Rating.GOOD, gameStart.plusSeconds(5), GameMode.SURVIVAL),
                    ReviewLog("repaso-2", "2", Rating.AGAIN, gameStart.plusSeconds(9), GameMode.SURVIVAL),
                ),
                repository.savedReviews,
            )
            assertEquals(scheduler.review(first.srs, Rating.GOOD, gameStart.plusSeconds(5)), srsOf("1"))
            assertEquals(scheduler.review(second.srs, Rating.AGAIN, gameStart.plusSeconds(9)), srsOf("2"))
        }

    @Test
    fun `S4 quedarse sin tiempo guarda un fallo de esa palabra`() =
        runTest {
            val (word) = givenWords("1")

            finishGame(USER, GameMode.TIME_ATTACK, listOf(answer(word, Rating.AGAIN, 15)))

            assertEquals(
                listOf(ReviewLog("repaso-1", "1", Rating.AGAIN, gameStart.plusSeconds(15), GameMode.TIME_ATTACK)),
                repository.savedReviews,
            )
            assertEquals(FsrsState.LEARNING, srsOf("1").fsrsState)
        }

    @Test
    fun `S5 al rendirse, la palabra sin responder no tiene repaso y las respondidas sí`() =
        runTest {
            val (first, second, shown) = givenWords("1", "2", "3")

            finishGame(USER, GameMode.SURVIVAL, listOf(answer(first, Rating.GOOD, 5), answer(second, Rating.GOOD, 9)))

            assertEquals(listOf("1", "2"), repository.savedReviews.map { it.wordId })
            assertEquals(shown, repository.getWord(USER, "3"))
        }

    @Test
    fun `rendirse sin responder nada no guarda nada`() =
        runTest {
            val (word) = givenWords("1")

            assertEquals(WriteResult.Done, finishGame(USER, GameMode.SURVIVAL, emptyList()))
            assertEquals(emptyList<ReviewLog>(), repository.savedReviews)
            assertEquals(word, repository.getWord(USER, "1"))
        }

    @Test
    fun `D2 guardar dos veces la misma partida deja un repaso por respuesta y el mismo SRS`() =
        runTest {
            val (first, second) = givenWords("1", "2")
            val answers = listOf(answer(first, Rating.GOOD, 5), answer(second, Rating.AGAIN, 9))
            finishGame(USER, GameMode.SURVIVAL, answers)
            val saved = repository.savedReviews
            val srs = listOf(srsOf("1"), srsOf("2"))

            assertEquals(WriteResult.Done, finishGame(USER, GameMode.SURVIVAL, answers))

            assertEquals(2, saved.size)
            assertEquals(saved, repository.savedReviews)
            assertEquals(srs, listOf(srsOf("1"), srsOf("2")))
        }

    @Test
    fun `D3 una palabra borrada durante la partida se omite y el resto se guarda`() =
        runTest {
            val (deleted, kept) = givenWords("1", "2")
            repository.deleteWord("1")

            val result = finishGame(USER, GameMode.SURVIVAL, listOf(answer(deleted, Rating.GOOD, 5), answer(kept, Rating.GOOD, 9)))

            assertEquals(WriteResult.Done, result)
            assertEquals(listOf("2"), repository.savedReviews.map { it.wordId })
            assertEquals(FsrsState.REVIEW, srsOf("2").fsrsState)
        }

    @Test
    fun `si ya hay un repaso posterior, el SRS es el de aplicarlos por orden de hora`() =
        runTest {
            val (word) = givenWords("1")
            val later = ReviewLog("posterior", "1", Rating.AGAIN, gameStart + Duration.ofHours(2), GameMode.SURVIVAL)
            repository.addReviews(USER, listOf(later)) { it, _ -> scheduler.review(it.srs, later.rating, later.reviewedAt) }

            finishGame(USER, GameMode.SURVIVAL, listOf(answer(word, Rating.GOOD, 0)))

            val expected = scheduler.review(scheduler.review(word.srs, Rating.GOOD, gameStart), Rating.AGAIN, later.reviewedAt)
            assertEquals(expected, srsOf("1"))
        }

    @Test
    fun `la hora de la respuesta se guarda en milisegundos`() =
        runTest {
            val (word) = givenWords("1")

            finishGame(USER, GameMode.SURVIVAL, listOf(answer(word, Rating.GOOD, 0).copy(answeredAt = gameStart.plusNanos(1_234_567))))

            assertEquals(gameStart.plusMillis(1), repository.savedReviews.single().reviewedAt)
            assertEquals(gameStart.plusMillis(1), srsOf("1").lastReviewAt)
        }

    @Test
    fun `un fallo al guardar se informa y devuelve Unexpected`() =
        runTest {
            val error = IllegalStateException("disco lleno")

            assertEquals(
                WriteResult.Unexpected,
                FinishGame(failingRepository(error), scheduler, reporter)(USER, GameMode.SURVIVAL, emptyList()),
            )
            assertEquals(listOf<Throwable>(error), reporter.reported)
        }

    @Test
    fun `D7 cancelar no informa de ningún error`() {
        val cancelled = FinishGame(failingRepository(CancellationException()), scheduler, reporter)

        assertThrows(CancellationException::class.java) { runTest { cancelled(USER, GameMode.SURVIVAL, emptyList()) } }
        assertEquals(emptyList<Throwable>(), reporter.reported)
    }

    private fun failingRepository(error: Exception): VocabularyRepository =
        object : VocabularyRepository by repository {
            override suspend fun addReviews(
                userId: String,
                reviews: List<ReviewLog>,
                srsAfter: (Word, List<ReviewLog>) -> SrsState,
            ) = throw error
        }

    private suspend fun givenWords(vararg ids: String): List<Word> =
        ids.map { id ->
            newWord(id, "de", "término $id", "traducción $id", null, Locale.forLanguageTag("es"), createdAt)
                .also { repository.addWord(USER, it) }
        }

    private fun answer(
        word: Word,
        rating: Rating,
        afterSeconds: Long,
    ) = Answer(
        question = Question(number = 1, word = word, options = emptyList(), correctIndex = 0, reviewId = "repaso-${word.id}"),
        rating = rating,
        answeredAt = gameStart.plusSeconds(afterSeconds),
    )

    private suspend fun srsOf(id: String): SrsState = checkNotNull(repository.getWord(USER, id)).srs
}
