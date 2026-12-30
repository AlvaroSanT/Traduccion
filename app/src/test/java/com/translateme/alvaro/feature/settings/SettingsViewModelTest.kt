package com.translateme.alvaro.feature.settings

import com.translateme.alvaro.MainDispatcherRule
import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.account.ObserveSession
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import com.translateme.alvaro.domain.srs.SrsConfig
import com.translateme.alvaro.domain.vocabulary.DeleteActiveVocabulary
import com.translateme.alvaro.domain.vocabulary.FakeVocabularyRepository
import com.translateme.alvaro.domain.vocabulary.ObserveVocabulary
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import com.translateme.alvaro.domain.vocabulary.Word
import com.translateme.alvaro.domain.vocabulary.newWord
import com.translateme.alvaro.ui.components.LanguageUi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.util.Locale

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val accounts = FakeAccountRepository().apply { session.value = googleSession }
    private val languages = FakeLanguageRepository().apply { active.value = mapOf("google" to "de", "guest" to "de") }
    private val vocabulary = FakeVocabularyRepository()

    @Test
    fun `muestra la version de la app desde el principio`() {
        assertEquals(SettingsUiState(versionName = "0.1.0", versionCode = 7), viewModel().uiState.value)
    }

    @Test
    fun `muestra el idioma activo y cuantas palabras tiene`() =
        runTest {
            givenWords("1", "2")
            vocabulary.addWord("google", word("3", "fr"))

            val state = collected(viewModel()).uiState.value

            assertEquals(LanguageUi("de", "Alemán"), state.language)
            assertEquals(2, state.wordCount)
            assertEquals("0.1.0", state.versionName)
        }

    @Test
    fun `sabe si la sesion es de invitado`() =
        runTest {
            val viewModel = collected(viewModel())
            assertFalse(viewModel.uiState.value.isGuest)

            accounts.session.value = accounts.guestSession
            runCurrent()

            assertTrue(viewModel.uiState.value.isGuest)
        }

    @Test
    fun `tocar Borrar vocabulario pide confirmacion, y cancelar no borra nada`() =
        runTest {
            givenWords("1")
            val viewModel = collected(viewModel())

            send(viewModel, SettingsEvent.DeleteVocabularyClicked)
            assertEquals(SettingsDialog.DELETE_VOCABULARY, viewModel.uiState.value.dialog)
            assertEquals(1, viewModel.uiState.value.wordCount)

            send(viewModel, SettingsEvent.DialogDismissed)
            assertNull(viewModel.uiState.value.dialog)
            assertNull(viewModel.uiState.value.message)
            assertEquals(1, viewModel.uiState.value.wordCount)
        }

    @Test
    fun `al confirmar borra las palabras del idioma activo, que lo sigue siendo, y avisa`() =
        runTest {
            givenWords("1", "2")
            vocabulary.addWord("google", word("3", "fr"))
            val viewModel = collected(viewModel())

            send(viewModel, SettingsEvent.DeleteVocabularyClicked)
            send(viewModel, SettingsEvent.DeleteVocabularyConfirmed)

            val state = viewModel.uiState.value
            assertNull(state.dialog)
            assertEquals(SettingsMessage.VOCABULARY_DELETED, state.message)
            assertEquals(LanguageUi("de", "Alemán"), state.language)
            assertEquals(0, state.wordCount)
            assertEquals(listOf("3"), vocabulary.observeWords("google", "fr").first().map { it.id })

            send(viewModel, SettingsEvent.MessageConsumed)
            assertNull(viewModel.uiState.value.message)
        }

    @Test
    fun `si no se puede borrar avisa y las palabras siguen`() =
        runTest {
            givenWords("1")
            val failing =
                object : VocabularyRepository by vocabulary {
                    override suspend fun deleteVocabulary(
                        userId: String,
                        languageCode: String,
                        now: Instant,
                    ): Unit = throw IllegalStateException()
                }
            val viewModel = collected(viewModel(failing))

            send(viewModel, SettingsEvent.DeleteVocabularyConfirmed)

            assertEquals(SettingsMessage.UNEXPECTED_ERROR, viewModel.uiState.value.message)
            assertEquals(1, viewModel.uiState.value.wordCount)
        }

    @Test
    fun `si no se pueden leer las palabras avisa y sigue mostrando lo demas`() =
        runTest {
            accounts.session.value = accounts.guestSession
            val failing =
                object : VocabularyRepository by vocabulary {
                    override fun observeWords(
                        userId: String,
                        languageCode: String,
                    ): Flow<List<Word>> = flow { throw IllegalStateException() }
                }

            val state = collected(viewModel(failing)).uiState.value

            val expected =
                SettingsUiState(isGuest = true, versionName = "0.1.0", versionCode = 7, message = SettingsMessage.UNEXPECTED_ERROR)
            assertEquals(expected, state)
        }

    private suspend fun givenWords(vararg ids: String) = ids.forEach { vocabulary.addWord("google", word(it, "de")) }

    private fun word(
        id: String,
        languageCode: String,
    ) = newWord(id, languageCode, "Umweg", "rodeo", null, Locale.forLanguageTag("es"), Instant.EPOCH)

    private fun viewModel(repository: VocabularyRepository = vocabulary) =
        SettingsViewModel(
            AppVersion(name = "0.1.0", code = 7),
            ObserveSession(accounts, FakeErrorReporter()),
            ObserveVocabulary(accounts, languages, repository, { Locale.forLanguageTag("es") }, SrsConfig(), FakeErrorReporter()),
            DeleteActiveVocabulary(accounts, languages, repository, Clock.systemUTC(), FakeErrorReporter()),
            { Locale.forLanguageTag("es") },
            CoroutineScope(UnconfinedTestDispatcher()),
        )

    private fun TestScope.collected(viewModel: SettingsViewModel): SettingsViewModel {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        // `combine` cede el turno entre emisiones.
        runCurrent()
        return viewModel
    }

    private fun TestScope.send(
        viewModel: SettingsViewModel,
        event: SettingsEvent,
    ) {
        viewModel.onEvent(event)
        runCurrent()
    }
}
