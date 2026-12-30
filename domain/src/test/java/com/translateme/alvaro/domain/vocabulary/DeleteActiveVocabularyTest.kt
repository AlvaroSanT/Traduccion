package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.common.WriteResult
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale

class DeleteActiveVocabularyTest {
    private val clock = Clock.fixed(Instant.parse("2026-02-03T10:00:00Z"), ZoneOffset.UTC)
    private val accounts = FakeAccountRepository().apply { session.value = guestSession }
    private val languages = FakeLanguageRepository().apply { active.value = mapOf("guest" to "de") }
    private val vocabulary = FakeVocabularyRepository()
    private val reporter = FakeErrorReporter()
    private val deleteActiveVocabulary = DeleteActiveVocabulary(accounts, languages, vocabulary, clock, reporter)

    @Test
    fun `borra las palabras del idioma activo, que lo sigue siendo, y no las de los demas`() =
        runTest {
            vocabulary.addWord("guest", word("1", "de"))
            val french = word("2", "fr")
            vocabulary.addWord("guest", french)

            assertEquals(WriteResult.Done, deleteActiveVocabulary())

            assertEquals(emptyList<Word>(), vocabulary.observeWords("guest", "de").first())
            assertEquals(listOf(french), vocabulary.observeWords("guest", "fr").first())
            assertEquals("de", languages.observeActiveLanguage("guest").first())
        }

    @Test
    fun `sin sesion o sin idioma activo es Unexpected y no borra nada`() =
        runTest {
            val word = word("1", "de")
            vocabulary.addWord("guest", word)

            languages.active.value = emptyMap()
            assertEquals(WriteResult.Unexpected, deleteActiveVocabulary())
            accounts.session.value = null
            assertEquals(WriteResult.Unexpected, deleteActiveVocabulary())

            assertEquals(2, reporter.reported.size)
            assertEquals(listOf(word), vocabulary.observeWords("guest", "de").first())
        }

    private fun word(
        id: String,
        languageCode: String,
    ) = newWord(id, languageCode, "Umweg", "rodeo", null, Locale.forLanguageTag("es"), Instant.EPOCH)
}
