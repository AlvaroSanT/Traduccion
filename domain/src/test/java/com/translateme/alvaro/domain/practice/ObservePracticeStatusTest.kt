package com.translateme.alvaro.domain.practice

import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import com.translateme.alvaro.domain.srs.FsrsState
import com.translateme.alvaro.domain.vocabulary.FakeVocabularyRepository
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import com.translateme.alvaro.domain.vocabulary.Word
import com.translateme.alvaro.domain.vocabulary.newWord
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class ObservePracticeStatusTest {
    private val start = Instant.parse("2026-01-10T10:00:00Z")
    private val accounts = FakeAccountRepository().apply { session.value = guestSession }
    private val languages = FakeLanguageRepository().apply { active.value = mapOf("guest" to "de") }
    private val vocabulary = FakeVocabularyRepository()
    private val reporter = FakeErrorReporter()

    @Test
    fun `cuenta las palabras que ya tocan, pero no las nuevas ni las que aun no`() =
        runTest {
            repeat(12) { add("due$it", dueIn = Duration.ofHours(-it.toLong())) }
            add("later", dueIn = Duration.ofDays(1))
            add("new", dueIn = null)

            assertEquals(12, observed().single().dueCount)
        }

    @Test
    fun `G1 - con 3 palabras falta 1`() =
        runTest {
            listOf("uno", "dos", "tres").forEach { add(it) }

            assertEquals(1, observed().single().missingWords)
        }

    @Test
    fun `G2 - con 4 palabras y dos con la misma traduccion normalizada falta 1`() =
        runTest {
            listOf("sí", "SI", "dos", "tres").forEachIndexed { index, translation -> add("$index", translation = translation) }

            assertEquals(1, observed().single().missingWords)
        }

    @Test
    fun `con 4 traducciones distintas o mas no falta ninguna`() =
        runTest {
            listOf("uno", "dos", "tres", "cuatro").forEach { add(it) }
            val statuses = observed()

            add("cinco")

            assertEquals(listOf(PracticeStatus(dueCount = 0, missingWords = 0)), statuses)
        }

    @Test
    fun `sin palabras faltan 4`() =
        runTest {
            assertEquals(listOf(PracticeStatus(dueCount = 0, missingWords = 4)), observed())
        }

    @Test
    fun `D9 - cada palabra que vence actualiza el aviso sola`() =
        runTest {
            add("first", dueIn = Duration.ofMinutes(5))
            add("second", dueIn = Duration.ofHours(30))
            val statuses = observed()

            advanceTimeBy(Duration.ofMinutes(5).toMillis())
            assertEquals(listOf(0), statuses.map { it.dueCount })

            runCurrent()
            assertEquals(listOf(0, 1), statuses.map { it.dueCount })

            advanceTimeBy(Duration.ofHours(30).toMillis())
            assertEquals(listOf(0, 1, 2), statuses.map { it.dueCount })
        }

    @Test
    fun `una palabra nueva o borrada en otro dispositivo cambia lo que falta`() =
        runTest {
            val statuses = observed()

            add("uno")
            vocabulary.deleteWord("uno")

            assertEquals(listOf(4, 3, 4), statuses.map { it.missingWords })
        }

    @Test
    fun `solo cuentan las palabras del idioma activo`() =
        runTest {
            add("uno")
            add("dos", languageCode = "fr")
            add("tres", languageCode = "fr", dueIn = Duration.ZERO)
            val statuses = observed()

            languages.selectLanguage("guest", "fr", start)

            assertEquals(listOf(PracticeStatus(0, 3), PracticeStatus(1, 2)), statuses)
        }

    @Test
    fun `sin sesion no emite`() =
        runTest {
            accounts.session.value = null

            assertEquals(emptyList<PracticeStatus>(), observed())
        }

    @Test
    fun `si falla se informa y el error llega a quien observa`() =
        runTest {
            val failing =
                object : VocabularyRepository by vocabulary {
                    override fun observeWords(
                        userId: String,
                        languageCode: String,
                    ): Flow<List<Word>> = flow { throw IllegalStateException() }
                }

            val failure = runCatching { useCase(failing)().toList() }.exceptionOrNull()

            assertTrue(failure is IllegalStateException)
            assertTrue(reporter.reported.single() is IllegalStateException)
        }

    /** Sin [dueIn] es una palabra nueva; con él, una repasada que vence entonces. */
    private suspend fun add(
        id: String,
        translation: String = id,
        languageCode: String = "de",
        dueIn: Duration? = null,
    ) {
        val word = newWord(id, languageCode, "Umweg", translation, null, Locale.forLanguageTag("es"), start.minus(Duration.ofDays(9)))
        val srs = if (dueIn == null) word.srs else word.srs.copy(due = start.plus(dueIn), fsrsState = FsrsState.REVIEW)
        vocabulary.addWord("guest", word.copy(srs = srs))
    }

    private fun TestScope.observed(): List<PracticeStatus> {
        val statuses = mutableListOf<PracticeStatus>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { useCase()().toList(statuses) }
        return statuses
    }

    private fun TestScope.useCase(repository: VocabularyRepository = vocabulary) =
        ObservePracticeStatus(accounts, languages, repository, virtualClock(), reporter)

    /** Avanza con el tiempo simulado del test. */
    private fun TestScope.virtualClock() =
        object : Clock() {
            override fun instant(): Instant = start.plusMillis(testScheduler.currentTime)

            override fun getZone(): ZoneId = ZoneOffset.UTC

            override fun withZone(zone: ZoneId): Clock = this
        }
}
