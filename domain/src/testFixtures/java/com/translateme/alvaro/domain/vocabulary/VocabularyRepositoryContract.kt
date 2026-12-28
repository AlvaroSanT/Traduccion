package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.srs.FsrsState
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
