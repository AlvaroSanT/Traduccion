package com.translateme.alvaro.feature.practice

import com.translateme.alvaro.MainDispatcherRule
import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.game.GameConfig
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import com.translateme.alvaro.domain.practice.ObservePracticeStatus
import com.translateme.alvaro.domain.srs.FsrsState
import com.translateme.alvaro.domain.vocabulary.FakeVocabularyRepository
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import com.translateme.alvaro.domain.vocabulary.Word
import com.translateme.alvaro.domain.vocabulary.newWord
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class PracticeViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val now = Instant.parse("2026-01-10T10:00:00Z")
    private val accounts = FakeAccountRepository().apply { session.value = guestSession }
    private val languages = FakeLanguageRepository().apply { active.value = mapOf("guest" to "de") }
    private val vocabulary = FakeVocabularyRepository()

    @Test
    fun `hasta conocer las palabras esta cargando`() = assertEquals(PracticeUiState(isLoading = true), viewModel().uiState.value)

    @Test
    fun `lleva las pendientes, las que faltan y los dos modos con sus cifras`() =
        runTest {
            addDue("uno")
            addDue("dos")

            val config =
                GameConfig(survivalLives = 5, timeAttackDuration = Duration.ofSeconds(20), timeAttackBonus = Duration.ofSeconds(4))
            val state = collected(viewModel(config = config)).uiState.value

            val modes = persistentListOf(GameModeUi.Survival(lives = 5), GameModeUi.TimeAttack(initialSeconds = 20, bonusSeconds = 4))
            assertEquals(PracticeUiState(isLoading = false, dueCount = 2, missingWords = 2, modes = modes), state)
        }

    @Test
    fun `si falla conserva lo que se veia`() =
        runTest {
            addDue("uno")
            val failing =
                object : VocabularyRepository by vocabulary {
                    override fun observeWords(
                        userId: String,
                        languageCode: String,
                    ): Flow<List<Word>> =
                        flow {
                            emitAll(vocabulary.observeWords(userId, languageCode).take(1))
                            throw IllegalStateException()
                        }
                }

            assertEquals(1, collected(viewModel(failing)).uiState.value.dueCount)
        }

    private suspend fun addDue(translation: String) {
        val word = newWord(translation, "de", "Umweg", translation, null, Locale.forLanguageTag("es"), now)
        vocabulary.addWord("guest", word.copy(srs = word.srs.copy(fsrsState = FsrsState.REVIEW)))
    }

    private fun viewModel(
        repository: VocabularyRepository = vocabulary,
        config: GameConfig = GameConfig(),
    ) = PracticeViewModel(
        ObservePracticeStatus(accounts, languages, repository, Clock.fixed(now, ZoneOffset.UTC), FakeErrorReporter()),
        config,
    )

    private fun TestScope.collected(viewModel: PracticeViewModel): PracticeViewModel {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }
}
