package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import com.translateme.alvaro.domain.srs.MasteryLevel
import com.translateme.alvaro.domain.srs.SrsConfig
import com.translateme.alvaro.domain.srs.masteryLevel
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

class AddWordTest {
    private val now = Instant.parse("2026-01-02T10:00:00Z")
    private val accounts = FakeAccountRepository().apply { session.value = guestSession }
    private val languages = FakeLanguageRepository().apply { active.value = mapOf("guest" to "de") }
    private val vocabulary = FakeVocabularyRepository()
    private val reporter = FakeErrorReporter()

    @Test
    fun `se guarda como Nueva en el idioma activo, sin espacios en los extremos`() =
        runTest {
            assertEquals(AddWordResult.Saved("id"), addWord()(" Umweg ", " Rodeo ", PartOfSpeech.NOUN))

            val saved = saved().single()
            assertEquals(newWord("id", "de", "Umweg", "Rodeo", PartOfSpeech.NOUN, Locale.forLanguageTag("es"), now), saved)
            assertEquals(MasteryLevel.NEW, saved.srs.masteryLevel(SrsConfig()))
        }

    @Test
    fun `el tipo es opcional`() =
        runTest {
            addWord()("Umweg", "rodeo", null)

            assertEquals(listOf<PartOfSpeech?>(null), saved().map { it.partOfSpeech })
        }

    @Test
    fun `la traduccion se normaliza en el idioma de traduccion, no en el del dispositivo si no esta soportado`() =
        runTest {
            // En azerí, la minúscula de "I" es "ı". ML Kit no lo tiene, así que se traduce al inglés.
            addWord(device = "az")("ich", "I", null)

            assertEquals(listOf("i"), saved().map { it.normalizedTranslation })
        }

    @Test
    fun `si algun campo no es valido dice cual y no guarda nada`() =
        runTest {
            val tooLong = "a".repeat(31)

            assertEquals(AddWordResult.Invalid(FieldProblem.EMPTY, null), addWord()("  ", "rodeo", null))
            assertEquals(AddWordResult.Invalid(null, FieldProblem.TOO_LONG), addWord()("Umweg", tooLong, null))
            assertEquals(AddWordResult.Invalid(FieldProblem.TOO_LONG, FieldProblem.EMPTY), addWord()(tooLong, "", null))

            assertEquals(emptyList<Word>(), saved())
            assertEquals(emptyList<Throwable>(), reporter.reported)
        }

    @Test
    fun `D8 un termino de 30 emojis se guarda`() =
        runTest {
            val term = "\uD83D\uDE00".repeat(30)

            addWord()(term, "rodeo", null)

            assertEquals(listOf(term), saved().map { it.term })
        }

    @Test
    fun `si falla es Unexpected y se informa`() =
        runTest {
            val error = IllegalStateException()

            assertEquals(AddWordResult.Unexpected, addWord(failingWith(error))("Umweg", "rodeo", null))
            assertEquals(listOf<Throwable>(error), reporter.reported)
        }

    @Test
    fun `sin sesion o sin idioma activo es Unexpected y no se guarda nada`() =
        runTest {
            languages.active.value = emptyMap()
            assertEquals(AddWordResult.Unexpected, addWord()("Umweg", "rodeo", null))

            accounts.session.value = null
            assertEquals(AddWordResult.Unexpected, addWord()("Umweg", "rodeo", null))

            assertEquals(2, reporter.reported.size)
            assertEquals(emptyList<Word>(), saved())
        }

    @Test
    fun `D7 cancelar no informa de ningun error`() {
        assertThrows(CancellationException::class.java) {
            runTest { addWord(failingWith(CancellationException()))("Umweg", "rodeo", null) }
        }
        assertEquals(emptyList<Throwable>(), reporter.reported)
    }

    private suspend fun saved() = vocabulary.observeWords("guest", "de").first()

    private fun failingWith(error: Exception) =
        object : VocabularyRepository by vocabulary {
            override suspend fun addWord(
                userId: String,
                word: Word,
            ) = throw error
        }

    private fun addWord(
        repository: VocabularyRepository = vocabulary,
        device: String = "es-ES",
    ) = AddWord(accounts, languages, repository, { Locale.forLanguageTag(device) }, { "id" }, Clock.fixed(now, ZoneOffset.UTC), reporter)
}
