package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class ObserveVocabularyTest {
    private val accounts = FakeAccountRepository()
    private val languages = FakeLanguageRepository()
    private val vocabulary = FakeVocabularyRepository()
    private val reporter = FakeErrorReporter()

    @Test
    fun `las palabras del idioma activo, primero las mas recientes`() =
        runTest {
            enterWith("de")
            vocabulary.addWord("guest", word("old", day = 1))
            vocabulary.addWord("guest", word("b", day = 3))
            vocabulary.addWord("guest", word("a", day = 3))
            vocabulary.addWord("guest", word("middle", day = 2))
            vocabulary.addWord("guest", word("french", languageCode = "fr", day = 4))
            vocabulary.addWord("google", word("other", day = 4))

            val snapshot = observed().single()

            assertEquals("de", snapshot.languageCode)
            assertEquals(listOf("a", "b", "middle", "old"), snapshot.words.map { it.id })
        }

    @Test
    fun `un idioma sin palabras tambien se conoce`() =
        runTest {
            enterWith("de")

            assertEquals(listOf(VocabularySnapshot("de", emptyList())), observed())
        }

    @Test
    fun `una palabra que llega de otro dispositivo aparece sola`() =
        runTest {
            enterWith("de")
            val snapshots = observed()

            vocabulary.addWord("guest", word("1", day = 1))

            assertEquals(listOf(emptyList(), listOf("1")), snapshots.map { snapshot -> snapshot.words.map { it.id } })
        }

    @Test
    fun `al cambiar de idioma llegan juntos el idioma y sus palabras`() =
        runTest {
            enterWith("de")
            vocabulary.addWord("guest", word("1", day = 1))
            vocabulary.addWord("guest", word("2", languageCode = "fr", day = 1))
            val snapshots = observed()

            languages.selectLanguage("guest", "fr", Instant.EPOCH)

            assertEquals(
                listOf("de" to listOf("1"), "fr" to listOf("2")),
                snapshots.map {
                    it.languageCode to
                        it.words.map { word -> word.id }
                },
            )
        }

    @Test
    fun `sin sesion o sin idioma activo no hay nada que ver`() =
        runTest {
            val snapshots = observed()
            accounts.session.value = accounts.guestSession

            assertEquals(emptyList<VocabularySnapshot>(), snapshots)
        }

    @Test
    fun `si falla se informa y el error llega a quien observa`() =
        runTest {
            enterWith("de")
            val failing =
                object : VocabularyRepository by vocabulary {
                    override fun observeWords(
                        userId: String,
                        languageCode: String,
                    ): Flow<List<Word>> = flow { throw IllegalStateException() }
                }

            val failure = runCatching { ObserveVocabulary(accounts, languages, failing, reporter)().toList() }.exceptionOrNull()

            assertTrue(failure is IllegalStateException)
            assertTrue(reporter.reported.single() is IllegalStateException)
        }

    private suspend fun enterWith(languageCode: String) {
        accounts.session.value = accounts.guestSession
        languages.selectLanguage("guest", languageCode, Instant.EPOCH)
    }

    private fun TestScope.observed(): List<VocabularySnapshot> {
        val snapshots = mutableListOf<VocabularySnapshot>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            ObserveVocabulary(accounts, languages, vocabulary, reporter)().toList(snapshots)
        }
        return snapshots
    }

    private fun word(
        id: String,
        languageCode: String = "de",
        day: Int,
    ) = newWord(
        id = id,
        languageCode = languageCode,
        term = "Umweg",
        translation = "rodeo",
        partOfSpeech = null,
        translationLocale = Locale.forLanguageTag("es"),
        now = Instant.parse("2026-01-0${day}T10:00:00Z"),
    )
}
