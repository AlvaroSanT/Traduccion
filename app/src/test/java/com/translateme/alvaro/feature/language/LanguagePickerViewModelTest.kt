package com.translateme.alvaro.feature.language

import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshots.Snapshot
import com.translateme.alvaro.MainDispatcherRule
import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import com.translateme.alvaro.domain.language.GetAvailableLanguages
import com.translateme.alvaro.domain.language.SelectStudyLanguage
import com.translateme.alvaro.domain.vocabulary.FakeVocabularyRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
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

    private fun viewModel(
        device: String = "es-ES",
        interfaceLanguage: String = "es",
    ) = LanguagePickerViewModel(
        GetAvailableLanguages { Locale.forLanguageTag(device) },
        SelectStudyLanguage(accounts, languages, FakeVocabularyRepository(), Clock.systemUTC(), FakeErrorReporter()),
        { Locale.forLanguageTag(interfaceLanguage) },
    )

    private fun names(viewModel: LanguagePickerViewModel) =
        viewModel.uiState.value.allLanguages
            .map { it.displayName }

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
