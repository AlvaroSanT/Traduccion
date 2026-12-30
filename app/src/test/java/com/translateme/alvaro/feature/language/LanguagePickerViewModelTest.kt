package com.translateme.alvaro.feature.language

import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshots.Snapshot
import com.translateme.alvaro.MainDispatcherRule
import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import com.translateme.alvaro.domain.language.GetAvailableLanguages
import com.translateme.alvaro.domain.language.LanguageRepository
import com.translateme.alvaro.domain.language.ObserveStudyLanguages
import com.translateme.alvaro.domain.language.SelectStudyLanguage
import com.translateme.alvaro.domain.language.StudyLanguage
import com.translateme.alvaro.domain.vocabulary.FakeVocabularyRepository
import com.translateme.alvaro.ui.components.LanguageUi
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class LanguagePickerViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val accounts = FakeAccountRepository().apply { session.value = guestSession }
    private val languages = FakeLanguageRepository()

    @Test
    fun `estan todos menos el de traduccion, con mayuscula y en orden alfabetico`() {
        val names = names(viewModel())

        assertEquals(58, names.size)
        assertFalse("Español" in names)
        assertEquals(listOf("Afrikáans", "Albanés", "Alemán", "Árabe"), names.take(4))
    }

    @Test
    fun `los nombres van en el idioma de la interfaz, aunque el dispositivo este en otro`() {
        val names = names(viewModel(device = "fr", interfaceLanguage = "en"))

        assertTrue("German" in names)
        assertFalse("French" in names)
    }

    @Test
    fun `buscar aleman encuentra Aleman con acento`() =
        runTest {
            val viewModel = collected(viewModel())

            viewModel.search("aleman")
            assertEquals(listOf("Alemán"), names(viewModel))

            viewModel.search(" LEMÁ ")
            assertEquals(listOf("Alemán"), names(viewModel))
        }

    @Test
    fun `sin coincidencias lo dice, y al borrar la busqueda vuelven todos`() =
        runTest {
            val viewModel = collected(viewModel())

            viewModel.search("klingon")
            assertTrue(viewModel.uiState.value.hasNoResults)
            assertEquals(emptyList<String>(), names(viewModel))

            viewModel.searchField.clearText()
            Snapshot.sendApplyNotifications()
            assertFalse(viewModel.uiState.value.hasNoResults)
            assertEquals(58, names(viewModel).size)
        }

    @Test
    fun `tocar un idioma lo elige`() =
        runTest {
            viewModel().onEvent(LanguagePickerEvent.LanguageSelected("de"))

            assertEquals(mapOf("guest" to "de"), languages.active.value)
        }

    @Test
    fun `mientras se guarda, y despues, se ignoran los demas toques`() =
        runTest {
            val saving = CompletableDeferred<Unit>()
            languages.onSelect = { saving.await() }
            val viewModel = viewModel()

            viewModel.onEvent(LanguagePickerEvent.LanguageSelected("de"))
            viewModel.onEvent(LanguagePickerEvent.LanguageSelected("fr"))
            saving.complete(Unit)
            viewModel.onEvent(LanguagePickerEvent.LanguageSelected("it"))

            assertEquals(listOf("de"), languages.selections.map { it.languageCode })
        }

    @Test
    fun `si no se puede guardar avisa, y se puede volver a tocar`() =
        runTest {
            languages.onSelect = { throw IllegalStateException() }
            val viewModel = collected(viewModel())

            viewModel.onEvent(LanguagePickerEvent.LanguageSelected("de"))
            assertTrue(viewModel.uiState.value.showUnexpectedError)

            viewModel.onEvent(LanguagePickerEvent.UnexpectedErrorConsumed)
            assertFalse(viewModel.uiState.value.showUnexpectedError)

            languages.onSelect = {}
            viewModel.onEvent(LanguagePickerEvent.LanguageSelected("de"))
            assertEquals(mapOf("guest" to "de"), languages.active.value)
        }

    @Test
    fun `al cambiar, Tus idiomas lleva las palabras y el activo, y no se repiten en Todos los idiomas`() =
        runTest {
            studyGermanAndArabic()

            val state = collected(viewModel(isFirstTime = false)).uiState.value

            assertFalse(state.isFirstTime)
            val german = StudyLanguageUi(LanguageUi("de", "Alemán"), wordCount = 2, isActive = true)
            val arabic = StudyLanguageUi(LanguageUi("ar", "Árabe"), wordCount = 0, isActive = false)
            assertEquals(listOf(german, arabic), state.myLanguages)
            assertEquals(listOf("Afrikáans", "Albanés", "Bengalí"), state.allLanguages.take(3).map { it.displayName })
            assertEquals(56, state.allLanguages.size)
        }

    @Test
    fun `hasta conocer Tus idiomas no ensena ninguno, para no repetirlos`() {
        val state = viewModel(isFirstTime = false).uiState.value

        assertEquals(LanguagePickerUiState(isFirstTime = false), state)
    }

    @Test
    fun `la primera vez no hay Tus idiomas`() =
        runTest {
            studyGermanAndArabic()

            val state = collected(viewModel()).uiState.value

            assertTrue(state.isFirstTime)
            assertEquals(emptyList<StudyLanguageUi>(), state.myLanguages)
            assertEquals(58, state.allLanguages.size)
        }

    @Test
    fun `la busqueda filtra las dos secciones`() =
        runTest {
            studyGermanAndArabic()
            val viewModel = collected(viewModel(isFirstTime = false))

            viewModel.search("ara")
            assertEquals(listOf("Árabe"), myNames(viewModel))
            assertFalse("Árabe" in names(viewModel))

            viewModel.search("aleman")
            assertEquals(listOf("Alemán"), myNames(viewModel))
            assertEquals(emptyList<String>(), names(viewModel))
            assertFalse(viewModel.uiState.value.hasNoResults)

            viewModel.search("klingon")
            assertTrue(viewModel.uiState.value.hasNoResults)
        }

    @Test
    fun `al elegir uno de los mios o uno nuevo pasa a ser el activo y termina`() =
        runTest {
            listOf("ar", "fr").forEach { code ->
                studyGermanAndArabic()
                val viewModel = collected(viewModel(isFirstTime = false))
                assertFalse(viewModel.uiState.value.isFinished)

                viewModel.onEvent(LanguagePickerEvent.LanguageSelected(code))

                assertEquals(mapOf("guest" to code), languages.active.value)
                assertTrue(viewModel.uiState.value.isFinished)

                viewModel.onEvent(LanguagePickerEvent.FinishConsumed)
                assertFalse(viewModel.uiState.value.isFinished)
            }
        }

    @Test
    fun `tocar el activo solo termina`() =
        runTest {
            studyGermanAndArabic()
            val viewModel = collected(viewModel(isFirstTime = false))

            viewModel.onEvent(LanguagePickerEvent.LanguageSelected("de"))

            assertTrue(viewModel.uiState.value.isFinished)
            assertEquals(emptyList<FakeLanguageRepository.Selection>(), languages.selections)
        }

    @Test
    fun `si no se puede guardar el cambio no termina`() =
        runTest {
            studyGermanAndArabic()
            languages.onSelect = { throw IllegalStateException() }
            val viewModel = collected(viewModel(isFirstTime = false))

            viewModel.onEvent(LanguagePickerEvent.LanguageSelected("ar"))

            assertTrue(viewModel.uiState.value.showUnexpectedError)
            assertFalse(viewModel.uiState.value.isFinished)
        }

    @Test
    fun `si no se pueden leer mis idiomas avisa`() =
        runTest {
            val failing =
                object : LanguageRepository by languages {
                    override fun observeStudyLanguages(userId: String): Flow<List<StudyLanguage>> = flow { throw IllegalStateException() }
                }

            val viewModel = collected(viewModel(isFirstTime = false, observed = failing))

            assertTrue(viewModel.uiState.value.showUnexpectedError)
        }

    private fun studyGermanAndArabic() {
        languages.wordCounts.value = mapOf("guest" to mapOf("ar" to 0, "de" to 2))
        languages.active.value = mapOf("guest" to "de")
    }

    private fun viewModel(
        device: String = "es-ES",
        interfaceLanguage: String = "es",
        isFirstTime: Boolean = true,
        observed: LanguageRepository = languages,
    ) = LanguagePickerViewModel(
        isFirstTime,
        ObserveStudyLanguages(accounts, observed, FakeErrorReporter()),
        GetAvailableLanguages { Locale.forLanguageTag(device) },
        SelectStudyLanguage(accounts, languages, FakeVocabularyRepository(), Clock.systemUTC(), FakeErrorReporter()),
        { Locale.forLanguageTag(interfaceLanguage) },
    )

    private fun names(viewModel: LanguagePickerViewModel) =
        viewModel.uiState.value.allLanguages
            .map { it.displayName }

    private fun myNames(viewModel: LanguagePickerViewModel) =
        viewModel.uiState.value.myLanguages
            .map { it.language.displayName }

    private fun LanguagePickerViewModel.search(text: String) {
        searchField.setTextAndPlaceCursorAtEnd(text)
        // En la app lo hace Compose.
        Snapshot.sendApplyNotifications()
    }

    private fun TestScope.collected(viewModel: LanguagePickerViewModel): LanguagePickerViewModel {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return viewModel
    }
}
