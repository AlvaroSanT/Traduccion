package com.translateme.alvaro.feature.vocabulary

import com.translateme.alvaro.MainDispatcherRule
import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import com.translateme.alvaro.domain.srs.FsrsState
import com.translateme.alvaro.domain.srs.MasteryLevel
import com.translateme.alvaro.domain.srs.SrsConfig
import com.translateme.alvaro.domain.vocabulary.FakeVocabularyRepository
import com.translateme.alvaro.domain.vocabulary.ObserveVocabulary
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import com.translateme.alvaro.domain.vocabulary.Word
import com.translateme.alvaro.domain.vocabulary.newWord
import com.translateme.alvaro.ui.components.LanguageUi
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
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class VocabularyViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val accounts = FakeAccountRepository().apply { session.value = guestSession }
    private val languages = FakeLanguageRepository().apply { active.value = mapOf("guest" to "de") }
    private val vocabulary = FakeVocabularyRepository()

    @Test
    fun `hasta conocer las palabras esta cargando`() {
        assertEquals(VocabularyUiState(language = null, content = VocabularyContent.Loading), viewModel().uiState.value)
    }

    @Test
    fun `cada palabra lleva termino, traduccion, tipo y estado SRS`() =
        runTest {
            val learned = word("1", PartOfSpeech.NOUN)
            vocabulary.addWord("guest", learned.copy(srs = learned.srs.copy(fsrsState = FsrsState.REVIEW, stability = 30.0)))

            val state = collected(viewModel()).uiState.value

            assertEquals(LanguageUi("de", "Alemán"), state.language)
            val item = WordItemUi("1", "Umweg", "rodeo", PartOfSpeech.NOUN, MasteryLevel.MASTERED)
            assertEquals(VocabularyContent.Words(persistentListOf(item)), state.content)
        }

    @Test
    fun `los dias para estar dominada salen de la configuracion`() =
        runTest {
            val learned = word("1")
            vocabulary.addWord("guest", learned.copy(srs = learned.srs.copy(fsrsState = FsrsState.REVIEW, stability = 30.0)))

            val state = collected(viewModel(srsConfig = SrsConfig(masteredStabilityDays = 40.0))).uiState.value

            assertEquals(MasteryLevel.REVIEW, (state.content as VocabularyContent.Words).items.single().masteryLevel)
        }

    @Test
    fun `un idioma sin palabras esta vacio, y la que llega de otro dispositivo aparece sola`() =
        runTest {
            val viewModel = collected(viewModel())
            assertEquals(VocabularyUiState(LanguageUi("de", "Alemán"), VocabularyContent.Empty), viewModel.uiState.value)

            vocabulary.addWord("guest", word("1"))

            assertEquals(listOf("1"), ids(viewModel))
        }

    @Test
    fun `el nombre del idioma va en el de la interfaz`() =
        runTest {
            assertEquals(LanguageUi("de", "German"), collected(viewModel(interfaceLanguage = "en")).uiState.value.language)
        }

    @Test
    fun `si falla avisa y conserva las palabras que se veian`() =
        runTest {
            vocabulary.addWord("guest", word("1"))
            val viewModel = collected(viewModel(failingAfter(1)))

            assertEquals(VocabularyError.UNEXPECTED, viewModel.uiState.value.errorMessage)
            assertEquals(listOf("1"), ids(viewModel))

            viewModel.onEvent(VocabularyEvent.ErrorConsumed)
            runCurrent()

            assertNull(viewModel.uiState.value.errorMessage)
            assertEquals(listOf("1"), ids(viewModel))
        }

    @Test
    fun `si falla antes de ver nada tambien avisa`() =
        runTest {
            val state = collected(viewModel(failingAfter(0))).uiState.value

            assertEquals(VocabularyUiState(errorMessage = VocabularyError.UNEXPECTED), state)
        }

    /** Emite [emissions] veces y falla. */
    private fun failingAfter(emissions: Int) =
        object : VocabularyRepository by vocabulary {
            override fun observeWords(
                userId: String,
                languageCode: String,
            ): Flow<List<Word>> =
                flow {
                    if (emissions > 0) emitAll(vocabulary.observeWords(userId, languageCode).take(emissions))
                    throw IllegalStateException()
                }
        }

    private fun viewModel(
        repository: VocabularyRepository = vocabulary,
        srsConfig: SrsConfig = SrsConfig(),
        interfaceLanguage: String = "es",
    ) = VocabularyViewModel(
        ObserveVocabulary(accounts, languages, repository, FakeErrorReporter()),
        srsConfig,
        { Locale.forLanguageTag(interfaceLanguage) },
    )

    private fun ids(viewModel: VocabularyViewModel) = (viewModel.uiState.value.content as VocabularyContent.Words).items.map { it.id }

    private fun word(
        id: String,
        partOfSpeech: PartOfSpeech? = null,
    ) = newWord(id, "de", "Umweg", "rodeo", partOfSpeech, Locale.forLanguageTag("es"), Instant.EPOCH)

    private fun TestScope.collected(viewModel: VocabularyViewModel): VocabularyViewModel {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        // `combine` cede el turno entre emisiones.
        runCurrent()
        return viewModel
    }
}
