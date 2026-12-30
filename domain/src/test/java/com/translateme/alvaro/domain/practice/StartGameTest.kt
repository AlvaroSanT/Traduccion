package com.translateme.alvaro.domain.practice

import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.game.QuestionFactory
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import com.translateme.alvaro.domain.srs.FsrsScheduler
import com.translateme.alvaro.domain.srs.FsrsState
import com.translateme.alvaro.domain.srs.QueueCandidate
import com.translateme.alvaro.domain.srs.SrsConfig
import com.translateme.alvaro.domain.vocabulary.FakeVocabularyRepository
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import com.translateme.alvaro.domain.vocabulary.newWord
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlin.random.Random

@OptIn(ExperimentalCoroutinesApi::class)
class StartGameTest {
    private val now = Instant.parse("2026-01-10T10:00:00Z")
    private val accounts = FakeAccountRepository().apply { session.value = guestSession }
    private val languages = FakeLanguageRepository().apply { active.value = mapOf("guest" to "de") }
    private val vocabulary = FakeVocabularyRepository()
    private val reporter = FakeErrorReporter()

    @Test
    fun `prepara una pregunta por palabra del idioma activo, primero las pendientes`() =
        runTest {
            listOf("uno", "dos", "tres").forEach { add(it) }
            add("pendiente", isDue = true)
            add("frances", languageCode = "fr")
            vocabulary.addWord("otro", word("ajena"))

            val game = startGame() as StartGameResult.Ready

            assertEquals("guest", game.userId)
            assertEquals(listOf("pendiente", "dos", "tres", "uno"), game.questions.map { it.word.id })
            assertEquals(listOf(1, 2, 3, 4), game.questions.map { it.number })
        }

    @Test
    fun `con 3 traducciones distintas no hay partida`() =
        runTest {
            listOf("uno", "dos", "tres").forEach { add(it) }
            add("repetida", translation = "Uno")

            assertEquals(StartGameResult.NotEnoughWords, startGame())
        }

    @Test
    fun `D6 con 4 palabras del mismo término no hay partida`() =
        runTest {
            listOf("uno", "dos", "tres", "cuatro").forEach { add(it, term = "Umweg") }

            assertEquals(StartGameResult.NotEnoughWords, startGame())
        }

    @Test
    fun `un fallo se informa y devuelve Unexpected`() =
        runTest {
            val error = IllegalStateException("disco")

            assertEquals(StartGameResult.Unexpected, startGame(failingWith(error)))
            assertEquals(listOf<Throwable>(error), reporter.reported)
        }

    @Test
    fun `sin idioma activo devuelve Unexpected`() =
        runTest {
            languages.active.value = emptyMap()

            assertEquals(StartGameResult.Unexpected, startGame())
            assertEquals(1, reporter.reported.size)
        }

    @Test
    fun `D7 cancelar no informa de ningún error`() {
        assertThrows(CancellationException::class.java) { runTest { startGame(failingWith(CancellationException())) } }
        assertEquals(emptyList<Throwable>(), reporter.reported)
    }

    private fun failingWith(error: Exception) =
        object : VocabularyRepository by vocabulary {
            override suspend fun getQueueCandidates(
                userId: String,
                languageCode: String,
            ): List<QueueCandidate> = throw error
        }

    private suspend fun startGame(
        repository: VocabularyRepository = vocabulary,
        dispatcher: CoroutineDispatcher = UnconfinedTestDispatcher(),
    ): StartGameResult {
        var lastId = 0
        val startGame =
            StartGame(
                accounts,
                languages,
                repository,
                FsrsScheduler(),
                SrsConfig(),
                QuestionFactory(Random(seed = 1)) { "repaso-${lastId++}" },
                Clock.fixed(now, ZoneOffset.UTC),
                reporter,
                dispatcher,
            )
        return startGame()
    }

    private fun word(
        id: String,
        languageCode: String = "de",
        term: String = "término $id",
        translation: String = id,
    ) = newWord(id, languageCode, term, translation, null, Locale.forLanguageTag("es"), now - Duration.ofDays(3))

    private suspend fun add(
        id: String,
        languageCode: String = "de",
        term: String = "término $id",
        translation: String = id,
        isDue: Boolean = false,
    ) {
        val word = word(id, languageCode, term, translation)
        val srs = if (isDue) word.srs.copy(fsrsState = FsrsState.REVIEW, due = now - Duration.ofDays(1)) else word.srs
        vocabulary.addWord("guest", word.copy(srs = srs))
    }
}
