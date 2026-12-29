package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.srs.FsrsState
import com.translateme.alvaro.domain.srs.QueueCandidate
import com.translateme.alvaro.domain.srs.Rating
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Instant
import java.util.Locale

/** Los mismos casos para el fake y para la implementación real, para que el fake no mienta. */
abstract class VocabularyRepositoryContract {
    protected abstract val repository: VocabularyRepository

    /** Crea el usuario y su idioma de estudio, si la implementación los necesita. */
    protected abstract suspend fun givenStudyLanguage(
        userId: String,
        languageCode: String,
    )

    /** Guarda un repaso de una palabra que ya existe. */
    protected abstract suspend fun givenReview(
        wordId: String,
        rating: Rating,
        at: Instant,
    )

    @Test
    fun `M1 las palabras de un usuario nunca aparecen en las consultas de otro`() =
        runTest {
            givenStudyLanguage("ana", "de")
            givenStudyLanguage("luis", "de")
            val anaWord = word(id = "1", term = "Umweg")
            val luisWord = word(id = "2", term = "Haus")
            repository.addWord("ana", anaWord)
            repository.addWord("luis", luisWord)

            assertEquals(listOf(anaWord), repository.observeWords("ana", "de").first())
            assertEquals(listOf(luisWord), repository.observeWords("luis", "de").first())
            assertEquals(anaWord, repository.getWord("ana", "1"))
            assertNull(repository.getWord("luis", "1"))
        }

    @Test
    fun `solo aparecen las palabras del idioma pedido`() =
        runTest {
            givenStudyLanguage("ana", "de")
            givenStudyLanguage("ana", "fr")
            val german = word(id = "1", languageCode = "de")
            repository.addWord("ana", german)
            repository.addWord("ana", word(id = "2", languageCode = "fr"))

            assertEquals(listOf(german), repository.observeWords("ana", "de").first())
        }

    @Test
    fun `una palabra guardada se lee con todos sus datos y como Nueva`() =
        runTest {
            givenStudyLanguage("ana", "de")
            val now = Instant.parse("2026-01-02T10:00:00.123456Z")
            repository.addWord(
                "ana",
                newWord("1", "de", " Übung ", " Práctica ", PartOfSpeech.NOUN, Locale.forLanguageTag("es"), now),
            )

            val saved = checkNotNull(repository.getWord("ana", "1"))

            val savedAt = Instant.parse("2026-01-02T10:00:00.123Z")
            assertEquals("de", saved.languageCode)
            assertEquals("Übung", saved.term)
            assertEquals("übung", saved.normalizedTerm)
            assertEquals("ubung", saved.searchTerm)
            assertEquals("Práctica", saved.translation)
            assertEquals("practica", saved.normalizedTranslation)
            assertEquals(PartOfSpeech.NOUN, saved.partOfSpeech)
            assertEquals(savedAt, saved.createdAt)
            assertEquals(savedAt, saved.updatedAt)
            assertEquals(FsrsState.NEW, saved.srs.fsrsState)
            assertEquals(savedAt, saved.srs.due)
            assertEquals(0, saved.srs.reps)
            assertEquals(0, saved.srs.lapses)
            assertNull(saved.srs.lastReviewAt)
        }

    @Test
    fun `el tipo de palabra es opcional`() =
        runTest {
            givenStudyLanguage("ana", "de")
            repository.addWord("ana", word(id = "1", partOfSpeech = null))

            assertNull(checkNotNull(repository.getWord("ana", "1")).partOfSpeech)
        }

    @Test
    fun `guardar dos veces el mismo id falla y no cambia la palabra`() =
        runTest {
            givenStudyLanguage("ana", "de")
            val original = word(id = "1", term = "Umweg")
            repository.addWord("ana", original)

            val failure = runCatching { repository.addWord("ana", word(id = "1", term = "Haus")) }

            assertThrows(Exception::class.java) { failure.getOrThrow() }
            assertEquals(original, repository.getWord("ana", "1"))
        }

    @Test
    fun `S3 cada palabra es candidata una sola vez, con su último acierto`() =
        runTest {
            givenStudyLanguage("ana", "de")
            val words = listOf("acertada", "fallada", "sin repasos").map { word(id = it) }
            words.forEach { repository.addWord("ana", it) }
            val firstReview = Instant.parse("2026-01-03T10:00:00Z")
            val lastCorrect = firstReview.plusSeconds(60)
            givenReview("acertada", Rating.GOOD, lastCorrect)
            givenReview("acertada", Rating.GOOD, firstReview)
            givenReview("acertada", Rating.AGAIN, lastCorrect.plusSeconds(60))
            givenReview("fallada", Rating.AGAIN, firstReview)

            assertEquals(
                listOf(
                    QueueCandidate(words[0], lastCorrectAt = lastCorrect),
                    QueueCandidate(words[1], lastCorrectAt = null),
                    QueueCandidate(words[2], lastCorrectAt = null),
                ),
                repository.getQueueCandidates("ana", "de").sortedBy { it.word.id },
            )
        }

    @Test
    fun `M1 solo son candidatas las palabras del usuario y del idioma pedidos`() =
        runTest {
            givenStudyLanguage("ana", "de")
            givenStudyLanguage("ana", "fr")
            givenStudyLanguage("luis", "de")
            val expected = word(id = "1", languageCode = "de")
            repository.addWord("ana", expected)
            repository.addWord("ana", word(id = "2", languageCode = "fr"))
            repository.addWord("luis", word(id = "3", languageCode = "de"))

            assertEquals(listOf(QueueCandidate(expected, null)), repository.getQueueCandidates("ana", "de"))
        }

    protected fun word(
        id: String,
        languageCode: String = "de",
        term: String = "Umweg",
        partOfSpeech: PartOfSpeech? = PartOfSpeech.NOUN,
    ): Word =
        newWord(
            id = id,
            languageCode = languageCode,
            term = term,
            translation = "rodeo",
            partOfSpeech = partOfSpeech,
            translationLocale = Locale.forLanguageTag("es"),
            now = Instant.parse("2026-01-02T10:00:00Z"),
        )
}
