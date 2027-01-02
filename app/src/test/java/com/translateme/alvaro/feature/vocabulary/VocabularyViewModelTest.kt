package com.translateme.alvaro.feature.vocabulary

import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshots.Snapshot
import androidx.lifecycle.SavedStateHandle
import com.translateme.alvaro.MainDispatcherRule
import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import com.translateme.alvaro.domain.language.FakeModelRepository
import com.translateme.alvaro.domain.language.ModelRepository
import com.translateme.alvaro.domain.language.ModelStatus
import com.translateme.alvaro.domain.language.ObserveActiveLanguage
import com.translateme.alvaro.domain.language.ObserveModelStatus
import com.translateme.alvaro.domain.srs.FsrsState
import com.translateme.alvaro.domain.srs.MasteryLevel
import com.translateme.alvaro.domain.srs.SrsConfig
import com.translateme.alvaro.domain.srs.SrsState
import com.translateme.alvaro.domain.vocabulary.ConfirmDeletions
import com.translateme.alvaro.domain.vocabulary.DeleteWord
import com.translateme.alvaro.domain.vocabulary.FakeVocabularyRepository
import com.translateme.alvaro.domain.vocabulary.ObservePendingDeletionCount
import com.translateme.alvaro.domain.vocabulary.ObserveVocabulary
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import com.translateme.alvaro.domain.vocabulary.UndoDeletions
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import com.translateme.alvaro.domain.vocabulary.Word
import com.translateme.alvaro.domain.vocabulary.WordSort
import com.translateme.alvaro.domain.vocabulary.newWord
import com.translateme.alvaro.ui.components.LanguageUi
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class VocabularyViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val accounts = FakeAccountRepository().apply { session.value = guestSession }
    private val languages = FakeLanguageRepository().apply { active.value = mapOf("guest" to "de") }
    private val vocabulary = FakeVocabularyRepository()
    private val models = FakeModelRepository()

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

    @Test
    fun `S10b borrar quita la palabra y suma a las pendientes, y deshacer las devuelve todas a su sitio`() =
        runTest {
            listOf("1", "2", "3").forEach { vocabulary.addWord("guest", word(it)) }
            val viewModel = collected(viewModel())

            viewModel.onEvent(VocabularyEvent.WordSwiped("2"))
            runCurrent()
            assertEquals(listOf("1", "3"), ids(viewModel))
            assertEquals(1, viewModel.uiState.value.pendingDeletionCount)

            viewModel.onEvent(VocabularyEvent.WordSwiped("1"))
            runCurrent()
            assertEquals(2, viewModel.uiState.value.pendingDeletionCount)

            viewModel.onEvent(VocabularyEvent.UndoDeletionClicked)
            runCurrent()
            assertEquals(listOf("1", "2", "3"), ids(viewModel))
            assertEquals(0, viewModel.uiState.value.pendingDeletionCount)
        }

    @Test
    fun `al borrar la ultima queda vacio, y al irse el aviso ya no se puede deshacer`() =
        runTest {
            vocabulary.addWord("guest", word("1"))
            val viewModel = collected(viewModel())

            viewModel.onEvent(VocabularyEvent.WordSwiped("1"))
            runCurrent()
            assertEquals(VocabularyContent.Empty, viewModel.uiState.value.content)
            assertEquals(1, viewModel.uiState.value.pendingDeletionCount)

            viewModel.onEvent(VocabularyEvent.DeletionSnackbarDismissed)
            viewModel.onEvent(VocabularyEvent.UndoDeletionClicked)
            runCurrent()
            assertEquals(VocabularyContent.Empty, viewModel.uiState.value.content)
            assertEquals(0, viewModel.uiState.value.pendingDeletionCount)
        }

    @Test
    fun `si no se puede borrar o deshacer avisa`() =
        runTest {
            vocabulary.addWord("guest", word("1"))
            val failing =
                object : VocabularyRepository by vocabulary {
                    override suspend fun markForDeletion(
                        userId: String,
                        id: String,
                        now: Instant,
                    ): Unit = throw IllegalStateException()

                    override suspend fun undoDeletions(userId: String): Unit = throw IllegalStateException()
                }
            val viewModel = collected(viewModel(failing))

            listOf(VocabularyEvent.WordSwiped("1"), VocabularyEvent.UndoDeletionClicked).forEach {
                viewModel.onEvent(it)
                runCurrent()
                assertEquals("$it", VocabularyError.UNEXPECTED, viewModel.uiState.value.errorMessage)
                assertEquals(listOf("1"), ids(viewModel))

                viewModel.onEvent(VocabularyEvent.ErrorConsumed)
                runCurrent()
            }
        }

    @Test
    fun `si falla la cuenta de borrados se siguen viendo las palabras`() =
        runTest {
            vocabulary.addWord("guest", word("1"))
            val failing =
                object : VocabularyRepository by vocabulary {
                    override fun observePendingDeletionCount(userId: String): Flow<Int> = flow { throw IllegalStateException() }
                }

            assertEquals(listOf("1"), ids(collected(viewModel(failing))))
        }

    @Test
    fun `al elegir un orden cambian el orden y la lista`() =
        runTest {
            vocabulary.addWord("guest", word("1", term = "doch", second = 2))
            vocabulary.addWord("guest", word("2", term = "Umweg", second = 3))
            vocabulary.addWord("guest", word("3", term = "aber", second = 1))
            val viewModel = collected(viewModel())
            assertEquals(WordSort.RECENT, viewModel.uiState.value.sort)
            assertEquals(listOf("2", "1", "3"), ids(viewModel))

            send(viewModel, VocabularyEvent.SortSelected(WordSort.ALPHABETICAL))

            assertEquals(WordSort.ALPHABETICAL, viewModel.uiState.value.sort)
            assertEquals(listOf("3", "1", "2"), ids(viewModel))
        }

    @Test
    fun `los estados marcados se suman, y al desmarcarlos todos se ven todas`() =
        runTest {
            givenOneWordPerLevel()
            val viewModel = collected(viewModel())

            send(viewModel, VocabularyEvent.LevelToggled(MasteryLevel.NEW))
            assertEquals(listOf("NEW"), ids(viewModel))
            send(viewModel, VocabularyEvent.LevelToggled(MasteryLevel.LEARNING))
            assertEquals(listOf("LEARNING", "NEW"), ids(viewModel))
            assertEquals(persistentSetOf(MasteryLevel.NEW, MasteryLevel.LEARNING), viewModel.uiState.value.levelFilter)

            send(viewModel, VocabularyEvent.LevelToggled(MasteryLevel.NEW))
            send(viewModel, VocabularyEvent.LevelToggled(MasteryLevel.LEARNING))
            assertEquals(persistentSetOf<MasteryLevel>(), viewModel.uiState.value.levelFilter)
            assertEquals(4, ids(viewModel).size)
        }

    @Test
    fun `sin coincidencias no esta vacio, y Quitar filtros las devuelve sin cambiar el orden`() =
        runTest {
            vocabulary.addWord("guest", word("1"))
            val viewModel = collected(viewModel())
            send(viewModel, VocabularyEvent.SortSelected(WordSort.MOST_FAILED))

            send(viewModel, VocabularyEvent.LevelToggled(MasteryLevel.MASTERED))
            assertEquals(VocabularyContent.NoResults, viewModel.uiState.value.content)

            send(viewModel, VocabularyEvent.ClearFiltersClicked)
            assertEquals(listOf("1"), ids(viewModel))
            assertEquals(persistentSetOf<MasteryLevel>(), viewModel.uiState.value.levelFilter)
            assertEquals(WordSort.MOST_FAILED, viewModel.uiState.value.sort)
        }

    @Test
    fun `con un filtro, un idioma sin palabras sigue estando vacio`() =
        runTest {
            val viewModel = collected(viewModel())

            send(viewModel, VocabularyEvent.LevelToggled(MasteryLevel.NEW))

            assertEquals(persistentSetOf(MasteryLevel.NEW), viewModel.uiState.value.levelFilter)
            assertEquals(VocabularyContent.Empty, viewModel.uiState.value.content)
        }

    @Test
    fun `el orden y el filtro sobreviven a la muerte del proceso, pero no a un arranque nuevo`() =
        runTest {
            givenOneWordPerLevel()
            val savedState = SavedStateHandle()
            val viewModel = collected(viewModel(savedState = savedState))
            send(viewModel, VocabularyEvent.SortSelected(WordSort.NEXT_REVIEW))
            send(viewModel, VocabularyEvent.LevelToggled(MasteryLevel.REVIEW))

            val restored = collected(viewModel(savedState = savedState.recreated())).uiState.value
            assertEquals(WordSort.NEXT_REVIEW, restored.sort)
            assertEquals(persistentSetOf(MasteryLevel.REVIEW), restored.levelFilter)
            assertEquals(1, (restored.content as VocabularyContent.Words).items.size)

            val restarted = collected(viewModel()).uiState.value
            assertEquals(WordSort.RECENT, restarted.sort)
            assertEquals(persistentSetOf<MasteryLevel>(), restarted.levelFilter)
            assertEquals(4, (restarted.content as VocabularyContent.Words).items.size)
        }

    @Test
    fun `al cambiar de idioma se mantienen el orden y el filtro`() =
        runTest {
            vocabulary.addWord("guest", word("de"))
            listOf("mot" to "fr1", "aimer" to "fr2").forEach { (term, id) ->
                vocabulary.addWord("guest", word(id, term = term, languageCode = "fr"))
            }
            val viewModel = collected(viewModel())
            send(viewModel, VocabularyEvent.SortSelected(WordSort.ALPHABETICAL))
            send(viewModel, VocabularyEvent.LevelToggled(MasteryLevel.NEW))

            languages.selectLanguage("guest", "fr", Instant.EPOCH)
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals("fr", state.language?.code)
            assertEquals(WordSort.ALPHABETICAL to setOf(MasteryLevel.NEW), state.sort to state.levelFilter.toSet())
            assertEquals(listOf("fr2", "fr1"), ids(viewModel))
        }

    @Test
    fun `si falla al filtrar avisa y conserva el filtro y las palabras que se veian`() =
        runTest {
            vocabulary.addWord("guest", word("1"))
            var isFailing = false
            val repository =
                object : VocabularyRepository by vocabulary {
                    override fun observeWords(
                        userId: String,
                        languageCode: String,
                    ): Flow<List<Word>> =
                        if (isFailing) flow { throw IllegalStateException() } else vocabulary.observeWords(userId, languageCode)
                }
            val viewModel = collected(viewModel(repository))

            isFailing = true
            send(viewModel, VocabularyEvent.LevelToggled(MasteryLevel.MASTERED))
            assertEquals(VocabularyError.UNEXPECTED, viewModel.uiState.value.errorMessage)
            assertEquals(listOf("1"), ids(viewModel))
            assertEquals(persistentSetOf<MasteryLevel>(), viewModel.uiState.value.levelFilter)

            isFailing = false
            send(viewModel, VocabularyEvent.LevelToggled(MasteryLevel.NEW))
            assertEquals(listOf("1"), ids(viewModel))
        }

    @Test
    fun `buscar filtra en directo, y sin coincidencias no esta vacio`() =
        runTest {
            vocabulary.addWord("guest", word("1", term = "Übung"))
            vocabulary.addWord("guest", word("2", term = "Haus"))
            val viewModel = collected(viewModel())

            send(viewModel, VocabularyEvent.SearchOpened)
            assertEquals(true, viewModel.uiState.value.isSearchOpen)
            assertEquals(listOf("1", "2"), ids(viewModel))

            search(viewModel, "ubu")
            assertEquals(listOf("1"), ids(viewModel))
            search(viewModel, "ubux")
            assertEquals(VocabularyContent.NoResults, viewModel.uiState.value.content)
            search(viewModel, "")
            assertEquals(listOf("1", "2"), ids(viewModel))
            assertEquals(true, viewModel.uiState.value.isSearchOpen)
        }

    @Test
    fun `la busqueda y el filtro se cumplen a la vez, y Quitar filtros vacia los dos`() =
        runTest {
            givenOneWordPerLevel()
            vocabulary.addWord("guest", word("Übung", term = "Übung"))
            val viewModel = collected(viewModel())
            send(viewModel, VocabularyEvent.LevelToggled(MasteryLevel.NEW))
            send(viewModel, VocabularyEvent.SearchOpened)
            search(viewModel, "umw")
            assertEquals(listOf("NEW"), ids(viewModel))

            search(viewModel, "haus")
            assertEquals(VocabularyContent.NoResults, viewModel.uiState.value.content)
            send(viewModel, VocabularyEvent.ClearFiltersClicked)

            assertEquals("", viewModel.searchField.text.toString())
            assertEquals(persistentSetOf<MasteryLevel>(), viewModel.uiState.value.levelFilter)
            assertEquals(5, ids(viewModel).size)
        }

    @Test
    fun `cerrar la busqueda la vacia y mantiene el filtro`() =
        runTest {
            givenOneWordPerLevel()
            val viewModel = collected(viewModel())
            send(viewModel, VocabularyEvent.LevelToggled(MasteryLevel.NEW))
            send(viewModel, VocabularyEvent.SearchOpened)
            search(viewModel, "haus")
            assertEquals(VocabularyContent.NoResults, viewModel.uiState.value.content)

            send(viewModel, VocabularyEvent.SearchClosed)

            assertEquals(false, viewModel.uiState.value.isSearchOpen)
            assertEquals("", viewModel.searchField.text.toString())
            assertEquals(listOf("NEW"), ids(viewModel))
        }

    @Test
    fun `al cambiar de idioma la busqueda se vacia, sin que se vean las palabras nuevas con ella`() =
        runTest {
            vocabulary.addWord("guest", word("de"))
            vocabulary.addWord("guest", word("fr", term = "mot", languageCode = "fr"))
            val viewModel = collected(viewModel())
            send(viewModel, VocabularyEvent.SortSelected(WordSort.ALPHABETICAL))
            send(viewModel, VocabularyEvent.LevelToggled(MasteryLevel.NEW))
            send(viewModel, VocabularyEvent.SearchOpened)
            search(viewModel, "umweg")
            val seen = mutableListOf<VocabularyUiState>()
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect(seen::add) }

            languages.selectLanguage("guest", "fr", Instant.EPOCH)
            Snapshot.sendApplyNotifications()
            runCurrent()

            val state = viewModel.uiState.value
            assertEquals(listOf("fr"), ids(viewModel))
            assertEquals(false, state.isSearchOpen)
            assertEquals("", viewModel.searchField.text.toString())
            assertEquals(WordSort.ALPHABETICAL to setOf(MasteryLevel.NEW), state.sort to state.levelFilter.toSet())
            assertEquals(emptyList<VocabularyUiState>(), seen.filter { it.language?.code == "fr" && it.isSearchOpen })
        }

    private fun TestScope.search(
        viewModel: VocabularyViewModel,
        text: String,
    ) {
        viewModel.searchField.setTextAndPlaceCursorAtEnd(text)
        // En la app lo hace Compose.
        Snapshot.sendApplyNotifications()
        runCurrent()
    }

    private suspend fun givenOneWordPerLevel() =
        listOf(
            MasteryLevel.NEW to newSrs,
            MasteryLevel.LEARNING to newSrs.copy(fsrsState = FsrsState.LEARNING),
            MasteryLevel.REVIEW to newSrs.copy(fsrsState = FsrsState.REVIEW, stability = 5.0),
            MasteryLevel.MASTERED to newSrs.copy(fsrsState = FsrsState.REVIEW, stability = 30.0),
        ).forEach { (level, srs) -> vocabulary.addWord("guest", word(level.name).copy(srs = srs)) }

    private val newSrs = SrsState.new(Instant.EPOCH)

    /** Lo que queda tras la muerte del proceso: solo lo que cabe en un `Bundle`. */
    private fun SavedStateHandle.recreated() = SavedStateHandle(keys().associateWith { get<Any?>(it) })

    private fun TestScope.send(
        viewModel: VocabularyViewModel,
        event: VocabularyEvent,
    ) {
        viewModel.onEvent(event)
        Snapshot.sendApplyNotifications()
        runCurrent()
    }

    @Test
    fun `lleva el estado del modelo del idioma activo, y cambia solo`() =
        runTest {
            models.statuses.value =
                mapOf(("de" to "es") to ModelStatus.DOWNLOADING, ("fr" to "es") to ModelStatus.WAITING_FOR_CONNECTION)
            val viewModel = collected(viewModel())
            assertEquals(ModelStatus.DOWNLOADING, viewModel.uiState.value.modelStatus)

            models.statuses.update { it + (("de" to "es") to ModelStatus.READY) }
            runCurrent()
            assertEquals(ModelStatus.READY, viewModel.uiState.value.modelStatus)

            languages.active.value = mapOf("guest" to "fr")
            runCurrent()
            assertEquals(ModelStatus.WAITING_FOR_CONNECTION, viewModel.uiState.value.modelStatus)
        }

    @Test
    fun `si no se puede leer el estado del modelo las palabras se ven igual`() =
        runTest {
            vocabulary.addWord("guest", word("1"))
            val failing =
                object : ModelRepository by models {
                    override fun observeStatus(
                        from: String,
                        to: String,
                    ): Flow<ModelStatus?> = flow { throw IllegalStateException() }
                }

            val viewModel = collected(viewModel(models = failing))

            assertEquals(listOf("1"), ids(viewModel))
            assertNull(viewModel.uiState.value.modelStatus)
            assertNull(viewModel.uiState.value.errorMessage)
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
        models: ModelRepository = this.models,
        srsConfig: SrsConfig = SrsConfig(),
        interfaceLanguage: String = "es",
        savedState: SavedStateHandle = SavedStateHandle(),
    ) = VocabularyViewModel(
        ObserveVocabulary(accounts, languages, repository, { Locale.forLanguageTag("es") }, srsConfig, FakeErrorReporter()),
        ObserveActiveLanguage(accounts, languages, FakeErrorReporter()),
        ObserveModelStatus(models, { Locale.forLanguageTag("es") }, FakeErrorReporter()),
        ObservePendingDeletionCount(accounts, repository, FakeErrorReporter()),
        DeleteWord(accounts, repository, Clock.systemUTC(), FakeErrorReporter()),
        UndoDeletions(accounts, repository, FakeErrorReporter()),
        ConfirmDeletions(accounts, repository, Clock.systemUTC(), FakeErrorReporter()),
        srsConfig,
        { Locale.forLanguageTag(interfaceLanguage) },
        CoroutineScope(UnconfinedTestDispatcher()),
        savedState,
    )

    private fun ids(viewModel: VocabularyViewModel) = (viewModel.uiState.value.content as VocabularyContent.Words).items.map { it.id }

    private fun word(
        id: String,
        partOfSpeech: PartOfSpeech? = null,
        term: String = "Umweg",
        languageCode: String = "de",
        second: Long = 0,
    ) = newWord(id, languageCode, term, "rodeo", partOfSpeech, Locale.forLanguageTag("es"), Instant.EPOCH.plusSeconds(second))

    private fun TestScope.collected(viewModel: VocabularyViewModel): VocabularyViewModel {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        // `combine` cede el turno entre emisiones.
        runCurrent()
        return viewModel
    }
}
