package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.common.WriteResult
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.domain.srs.Rating
import com.translateme.alvaro.domain.srs.ReviewLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale

class DeletionsTest {
    private val now = Instant.parse("2026-02-03T10:00:00Z")
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val accounts = FakeAccountRepository().apply { session.value = guestSession }
    private val vocabulary = FakeVocabularyRepository()
    private val reporter = FakeErrorReporter()

    private val deleteWord = DeleteWord(accounts, vocabulary, clock, reporter)
    private val undoDeletions = UndoDeletions(accounts, vocabulary, reporter)
    private val confirmDeletions = ConfirmDeletions(accounts, vocabulary, clock, reporter)
    private val pendingCount = ObservePendingDeletionCount(accounts, vocabulary, reporter)

    @Test
    fun `S10 al borrar una palabra y deshacer vuelve con su historial`() =
        runTest {
            val word = existing("1")

            assertEquals(WriteResult.Done, deleteWord("1"))
            assertEquals(emptyList<Word>(), words())
            assertEquals(1, pendingCount().first())

            assertEquals(WriteResult.Done, undoDeletions())
            assertEquals(listOf(word), words())
            assertEquals(listOf("repaso 1"), vocabulary.savedReviews.map { it.id })
            assertEquals(0, pendingCount().first())
        }

    @Test
    fun `S10b al borrar dos seguidas y deshacer vuelven las dos con su historial`() =
        runTest {
            val both = listOf(existing("1"), existing("2"))
            both.forEach { deleteWord(it.id) }
            assertEquals(2, pendingCount().first())

            undoDeletions()

            assertEquals(both, words())
            assertEquals(listOf("repaso 1", "repaso 2"), vocabulary.savedReviews.map { it.id })
        }

    @Test
    fun `al confirmar se borran todas y ya no se pueden deshacer`() =
        runTest {
            listOf("1", "2").forEach {
                existing(it)
                deleteWord(it)
            }

            assertEquals(WriteResult.Done, confirmDeletions())
            undoDeletions()

            assertEquals(emptyList<Word>(), words())
            assertEquals(emptyList<ReviewLog>(), vocabulary.savedReviews)
            assertEquals(0, pendingCount().first())
        }

    @Test
    fun `sin sesion no hay borrados pendientes y escribir es Unexpected`() =
        runTest {
            existing("1")
            deleteWord("1")
            accounts.session.value = null

            assertEquals(0, pendingCount().first())
            assertEquals(List(3) { WriteResult.Unexpected }, listOf(deleteWord("1"), undoDeletions(), confirmDeletions()))
            assertEquals(3, reporter.reported.size)
        }

    @Test
    fun `D7 cancelar no informa de ningun error`() {
        val cancelled =
            object : VocabularyRepository by vocabulary {
                override suspend fun markForDeletion(
                    userId: String,
                    id: String,
                    now: Instant,
                ) = throw CancellationException()
            }

        assertThrows(CancellationException::class.java) { runTest { DeleteWord(accounts, cancelled, clock, reporter)("1") } }
        assertEquals(emptyList<Throwable>(), reporter.reported)
    }

    /** Una palabra con un repaso. */
    private suspend fun existing(id: String): Word {
        val word = newWord(id, "de", "Umweg $id", "rodeo", null, Locale.forLanguageTag("es"), Instant.EPOCH)
        vocabulary.addWord("guest", word)
        vocabulary.addReviews("guest", listOf(ReviewLog("repaso $id", id, Rating.GOOD, now, GameMode.SURVIVAL))) { it, _ -> it.srs }
        return word
    }

    private suspend fun words() = vocabulary.observeWords("guest", "de").first()
}
