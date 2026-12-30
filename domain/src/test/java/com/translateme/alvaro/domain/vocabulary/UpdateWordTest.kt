package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.srs.FsrsState
import com.translateme.alvaro.domain.srs.MasteryLevel
import com.translateme.alvaro.domain.srs.SrsConfig
import com.translateme.alvaro.domain.srs.SrsState
import com.translateme.alvaro.domain.srs.masteryLevel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale

class UpdateWordTest {
    private val createdAt = Instant.parse("2026-01-02T10:00:00Z")
    private val now = Instant.parse("2026-02-03T10:00:00Z")
    private val spanish = Locale.forLanguageTag("es")
    private val accounts = FakeAccountRepository().apply { session.value = guestSession }
    private val vocabulary = FakeVocabularyRepository()
    private val reporter = FakeErrorReporter()

    @Test
    fun `se guardan los textos, sin espacios en los extremos, y el tipo`() =
        runTest {
            val word = existing("1", "Umweg", "rodeo")

            assertEquals(UpdateWordResult.Saved, updateWord()("1", " Übung ", " Práctica ", PartOfSpeech.NOUN))

            val expected =
                word.copy(
                    term = "Übung",
                    normalizedTerm = "übung",
                    searchTerm = "ubung",
                    translation = "Práctica",
                    normalizedTranslation = "practica",
                    partOfSpeech = PartOfSpeech.NOUN,
                    updatedAt = now,
                )
            assertEquals(expected, saved("1"))
        }

    @Test
    fun `S9 cambiar la traduccion de una palabra Dominada no cambia su estado SRS`() =
        runTest {
            val mastered =
                SrsState(
                    due = Instant.parse("2026-06-01T10:00:00Z"),
                    stability = 150.0,
                    difficulty = 4.5,
                    reps = 9,
                    lapses = 1,
                    fsrsState = FsrsState.REVIEW,
                    lastReviewAt = Instant.parse("2026-01-20T10:00:00Z"),
                )
            assertEquals(MasteryLevel.MASTERED, mastered.masteryLevel(SrsConfig()))
            existing("1", "Umweg", "rodeo", srs = mastered)

            assertEquals(UpdateWordResult.Saved, updateWord()("1", "Umweg", "desvío", null))

            assertEquals("desvío", saved("1")?.translation)
            assertEquals(mastered, saved("1")?.srs)
        }

    @Test
    fun `con el reloj atrasado, la fecha de cambio avanza igual`() =
        runTest {
            existing("1", "Umweg", "rodeo", at = now.plusSeconds(60))

            updateWord()("1", "Umweg", "desvío", null)

            assertEquals(now.plusSeconds(60).plusMillis(1), saved("1")?.updatedAt)
        }

    @Test
    fun `si coincide con otra palabra avisa de cual es y no guarda nada`() =
        runTest {
            val word = existing("1", "Umweg", "rodeo")
            val other = existing("2", "bank", "Banco")

            assertEquals(UpdateWordResult.Duplicate(other), updateWord()("1", " Bank", "banco ", null))

            assertEquals(word, saved("1"))
        }

    @Test
    fun `la propia palabra no cuenta como duplicada`() =
        runTest {
            existing("1", "umweg", "rodeo")

            assertEquals(UpdateWordResult.Saved, updateWord()("1", "Umweg", "Rodeo", null))

            assertEquals("Umweg", saved("1")?.term)
        }

    @Test
    fun `la misma palabra en otro idioma o de otro usuario no es un duplicado`() =
        runTest {
            existing("1", "Umweg", "rodeo")
            existing("2", "Umweg", "desvío", languageCode = "nl")
            existing("3", "Umweg", "desvío", userId = "luis")

            assertEquals(UpdateWordResult.Saved, updateWord()("1", "Umweg", "desvío", null))
        }

    @Test
    fun `si ya no existe, es de otro o se borra justo antes de guardar es NotFound`() =
        runTest {
            existing("ajena", "Umweg", "rodeo", userId = "luis")
            assertEquals(UpdateWordResult.NotFound, updateWord()("no existe", "Umweg", "rodeo", null))
            assertEquals(UpdateWordResult.NotFound, updateWord()("ajena", "Umweg", "desvío", null))

            existing("1", "Umweg", "rodeo")
            val deletedMeanwhile = repositoryThat { vocabulary.deleteWord("1") }
            assertEquals(UpdateWordResult.NotFound, updateWord(deletedMeanwhile)("1", "Umweg", "desvío", null))

            assertEquals(emptyList<Throwable>(), reporter.reported)
        }

    @Test
    fun `una palabra borrada es NotFound aunque lo escrito coincida con otra`() =
        runTest {
            existing("2", "Umweg", "rodeo")

            assertEquals(UpdateWordResult.NotFound, updateWord()("1", "Umweg", "rodeo", null))
        }

    @Test
    fun `si algun campo no es valido dice cual y no guarda nada`() =
        runTest {
            val word = existing("1", "Umweg", "rodeo")
            val tooLong = "a".repeat(31)

            assertEquals(UpdateWordResult.Invalid(FieldProblem.EMPTY, null), updateWord()("1", "  ", "rodeo", null))
            assertEquals(UpdateWordResult.Invalid(null, FieldProblem.TOO_LONG), updateWord()("1", "Umweg", tooLong, null))

            assertEquals(word, saved("1"))
        }

    @Test
    fun `si falla o no hay sesion es Unexpected y se informa`() =
        runTest {
            existing("1", "Umweg", "rodeo")
            val error = IllegalStateException()

            assertEquals(UpdateWordResult.Unexpected, updateWord(repositoryThat { throw error })("1", "Umweg", "desvío", null))
            assertEquals(listOf<Throwable>(error), reporter.reported)

            accounts.session.value = null
            assertEquals(UpdateWordResult.Unexpected, updateWord()("1", "Umweg", "desvío", null))
            assertEquals(2, reporter.reported.size)
        }

    @Test
    fun `D7 cancelar no informa de ningun error`() {
        assertThrows(CancellationException::class.java) {
            runTest {
                existing("1", "Umweg", "rodeo")
                updateWord(repositoryThat { throw CancellationException() })("1", "Umweg", "desvío", null)
            }
        }
        assertEquals(emptyList<Throwable>(), reporter.reported)
    }

    private suspend fun existing(
        id: String,
        term: String,
        translation: String,
        languageCode: String = "de",
        userId: String = "guest",
        at: Instant = createdAt,
        srs: SrsState = SrsState.new(at),
    ): Word =
        newWord(id, languageCode, term, translation, null, spanish, at)
            .copy(srs = srs)
            .also { vocabulary.addWord(userId, it) }

    private suspend fun saved(id: String) = vocabulary.getWord("guest", id)

    /** Hace algo justo antes de guardar. */
    private fun repositoryThat(beforeUpdate: () -> Unit) =
        object : VocabularyRepository by vocabulary {
            override suspend fun updateWord(
                userId: String,
                word: Word,
            ): Boolean {
                beforeUpdate()
                return vocabulary.updateWord(userId, word)
            }
        }

    private fun updateWord(repository: VocabularyRepository = vocabulary) =
        UpdateWord(accounts, repository, { spanish }, Clock.fixed(now, ZoneOffset.UTC), reporter)
}
