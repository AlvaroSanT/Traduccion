package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import com.translateme.alvaro.domain.srs.FsrsState
import com.translateme.alvaro.domain.srs.MasteryLevel
import com.translateme.alvaro.domain.srs.SrsConfig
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
    private val spanish = Locale.forLanguageTag("es")
    private var deviceLocale = spanish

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

            val failure =
                runCatching {
                    ObserveVocabulary(
                        accounts,
                        languages,
                        failing,
                        { spanish },
                        SrsConfig(),
                        reporter,
                    )().toList()
                }.exceptionOrNull()

            assertTrue(failure is IllegalStateException)
            assertTrue(reporter.reported.single() is IllegalStateException)
        }

    @Test
    fun `Alfabetico no distingue mayusculas ni acentos`() =
        runTest {
            enterWith("de")
            listOf("Zug", "über", "Apfel", "Ulm", "ändern").forEach { vocabulary.addWord("guest", word(it, day = 1, term = it)) }

            assertEquals(listOf("ändern", "Apfel", "über", "Ulm", "Zug"), ids(sort = WordSort.ALPHABETICAL))
        }

    @Test
    fun `Proximo repaso va de la fecha mas cercana a la mas lejana, con las nuevas en la de su creacion`() =
        runTest {
            enterWith("de")
            givenReviewed("later", dueDay = 9, lapses = 0)
            givenReviewed("overdue", dueDay = 2, lapses = 0)
            vocabulary.addWord("guest", word("new", day = 3))
            givenReviewed("b", dueDay = 5, lapses = 0)
            givenReviewed("a", dueDay = 5, lapses = 0)

            assertEquals(listOf("overdue", "new", "a", "b", "later"), ids(sort = WordSort.NEXT_REVIEW))
        }

    @Test
    fun `Mas falladas va de mas a menos fallos y, si empatan, por el proximo repaso`() =
        runTest {
            enterWith("de")
            vocabulary.addWord("guest", word("new", day = 1))
            givenReviewed("one", dueDay = 2, lapses = 1)
            givenReviewed("three, later", dueDay = 8, lapses = 3)
            givenReviewed("three, sooner", dueDay = 4, lapses = 3)

            assertEquals(listOf("three, sooner", "three, later", "one", "new"), ids(sort = WordSort.MOST_FAILED))
        }

    @Test
    fun `solo llegan las palabras de los estados pedidos, en su orden, y cuantas hay en total`() =
        runTest {
            enterWith("de")
            vocabulary.addWord("guest", word("new", day = 1))
            givenReviewed("learning", FsrsState.LEARNING)
            givenReviewed("relearning", FsrsState.RELEARNING)
            givenReviewed("review", stability = 5.0)
            givenReviewed("mastered", stability = 30.0)

            val filtered = observed(levels = setOf(MasteryLevel.NEW, MasteryLevel.LEARNING)).single()
            assertEquals(listOf("learning", "relearning", "new"), filtered.words.map { it.id })
            assertEquals(5, filtered.totalCount)

            assertEquals(listOf("mastered"), ids(levels = setOf(MasteryLevel.MASTERED)))
            assertEquals(emptyList<String>(), ids(levels = setOf(MasteryLevel.MASTERED), config = SrsConfig(masteredStabilityDays = 40.0)))
        }

    @Test
    fun `se busca por el termino o por la traduccion, sin distinguir mayusculas ni acentos`() =
        runTest {
            enterWith("de")
            vocabulary.addWord("guest", word("Übung", day = 1, term = "Übung", translation = "práctica"))
            vocabulary.addWord("guest", word("Umweg", day = 2))

            listOf("ubu", "PRACT", "ÜBUNG", " bun ", "áctica").forEach { assertEquals(it, listOf("Übung"), ids(query = it)) }
            assertEquals(listOf("Umweg", "Übung"), ids(query = "u"))
            assertEquals(listOf("Umweg", "Übung"), ids(query = "  "))
            assertEquals(emptyList<String>(), ids(query = "Haus"))
        }

    @Test
    fun `cada texto se busca con las minusculas de su idioma`() =
        runTest {
            enterWith("tr")
            vocabulary.addWord("guest", word("term", languageCode = "tr", day = 2, term = "ISPARTA", translation = "ciudad"))
            vocabulary.addWord("guest", word("translation", languageCode = "tr", day = 1, term = "ada", translation = "ISLA"))
            vocabulary.addWord("guest", word("other", languageCode = "tr", day = 3, term = "ada", translation = "casa"))

            // En turco, la minúscula de "I" es "ı".
            assertEquals(listOf("term", "translation"), ids(query = "IS"))
        }

    @Test
    fun `la busqueda y los estados se cumplen a la vez, en su orden, y el total no cambia`() =
        runTest {
            enterWith("de")
            vocabulary.addWord("guest", word("old", day = 1, term = "Übung"))
            vocabulary.addWord("guest", word("new", day = 3, term = "Übung"))
            vocabulary.addWord("guest", word("other", day = 4, term = "Haus"))
            givenReviewed("reviewed")

            val found = observed(levels = setOf(MasteryLevel.NEW), query = "u").single()
            assertEquals(listOf("other", "new", "old"), found.words.map { it.id })
            assertEquals(listOf("new", "old"), ids(levels = setOf(MasteryLevel.NEW), query = "ub"))
            assertEquals(4, found.totalCount)
        }

    private fun TestScope.ids(
        sort: WordSort = WordSort.RECENT,
        levels: Set<MasteryLevel> = emptySet(),
        config: SrsConfig = SrsConfig(),
        query: String = "",
    ) = observed(sort, levels, config, query).single().words.map { it.id }

    private suspend fun givenReviewed(
        id: String,
        state: FsrsState = FsrsState.REVIEW,
        stability: Double = 5.0,
        dueDay: Int = 9,
        lapses: Int = 0,
    ) {
        val word = word(id, day = 2)
        val due = Instant.parse("2026-01-0${dueDay}T10:00:00Z")
        vocabulary.addWord("guest", word.copy(srs = word.srs.copy(due = due, fsrsState = state, stability = stability, lapses = lapses)))
    }

    private suspend fun enterWith(languageCode: String) {
        accounts.session.value = accounts.guestSession
        languages.selectLanguage("guest", languageCode, Instant.EPOCH)
    }

    private fun TestScope.observed(
        sort: WordSort = WordSort.RECENT,
        levels: Set<MasteryLevel> = emptySet(),
        config: SrsConfig = SrsConfig(),
        query: String = "",
    ): List<VocabularySnapshot> {
        val snapshots = mutableListOf<VocabularySnapshot>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            ObserveVocabulary(accounts, languages, vocabulary, { deviceLocale }, config, reporter)(sort, levels, query).toList(snapshots)
        }
        return snapshots
    }

    private fun word(
        id: String,
        languageCode: String = "de",
        day: Int,
        term: String = "Umweg",
        translation: String = "rodeo",
        translationLocale: Locale = spanish,
    ) = newWord(
        id = id,
        languageCode = languageCode,
        term = term,
        translation = translation,
        partOfSpeech = null,
        translationLocale = translationLocale,
        now = Instant.parse("2026-01-0${day}T10:00:00Z"),
    )
}
