package com.translateme.alvaro.feature.vocabulary

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshots.Snapshot
import androidx.lifecycle.SavedStateHandle
import com.translateme.alvaro.MainDispatcherRule
import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import com.translateme.alvaro.domain.vocabulary.AddWord
import com.translateme.alvaro.domain.vocabulary.FakeVocabularyRepository
import com.translateme.alvaro.domain.vocabulary.GetWord
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import com.translateme.alvaro.domain.vocabulary.Word
import com.translateme.alvaro.domain.vocabulary.newWord
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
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
class WordFormViewModelTest {
    @get:Rule
    val mainDispatcher = MainDispatcherRule()

    private val vocabulary = FakeVocabularyRepository()
    private var addings = 0

    /** Lo que pasa antes de guardar. */
    private var onAdd: suspend () -> Unit = {}

    @Test
    fun `empieza vacio y sin poder guardar`() =
        runTest {
            assertEquals(WordFormUiState(), collected(viewModel()).uiState.value)
        }

    @Test
    fun `se puede guardar cuando el termino y la traduccion son validos`() =
        runTest {
            val viewModel = collected(viewModel())

            write(viewModel.termField, "Umweg")
            assertFalse(viewModel.uiState.value.canSave)

            write(viewModel.translationField, "rodeo")
            assertTrue(viewModel.uiState.value.canSave)

            listOf("", "   ", "a".repeat(31)).forEach { invalid ->
                write(viewModel.termField, invalid)
                assertFalse("«$invalid» como término", viewModel.uiState.value.canSave)
                write(viewModel.termField, "a".repeat(30))
                assertTrue(viewModel.uiState.value.canSave)

                write(viewModel.translationField, invalid)
                assertFalse("«$invalid» como traducción", viewModel.uiState.value.canSave)
                write(viewModel.translationField, " " + "a".repeat(30) + " ")
                assertTrue(viewModel.uiState.value.canSave)
            }
        }

    @Test
    fun `con mas de 30 caracteres avisa en ese campo y no recorta el texto`() =
        runTest {
            val viewModel = collected(viewModel())
            val tooLong = "a".repeat(31)

            write(viewModel.termField, tooLong)
            assertEquals(WordFormUiState(termError = FieldError.TOO_LONG), viewModel.uiState.value)

            write(viewModel.translationField, tooLong)
            assertEquals(FieldError.TOO_LONG, viewModel.uiState.value.translationError)
            assertEquals(tooLong, viewModel.termField.text.toString())

            write(viewModel.termField, "a".repeat(30))
            assertNull(viewModel.uiState.value.termError)
        }

    @Test
    fun `un campo vacio no es un error a la vista`() =
        runTest {
            val viewModel = collected(viewModel())

            write(viewModel.termField, "  ")

            assertEquals(WordFormUiState(), viewModel.uiState.value)
        }

    @Test
    fun `el tipo se marca, se cambia y se desmarca al volver a tocarlo`() =
        runTest {
            val viewModel = collected(viewModel())
            val seen =
                listOf(PartOfSpeech.NOUN, PartOfSpeech.VERB, PartOfSpeech.VERB).map {
                    viewModel.onEvent(WordFormEvent.PartOfSpeechToggled(it))
                    runCurrent()
                    viewModel.uiState.value.partOfSpeech
                }

            assertEquals(listOf(PartOfSpeech.NOUN, PartOfSpeech.VERB, null), seen)
        }

    @Test
    fun `guardar añade la palabra y pide cerrar una sola vez`() =
        runTest {
            val viewModel = collected(filled())
            viewModel.onEvent(WordFormEvent.PartOfSpeechToggled(PartOfSpeech.NOUN))

            viewModel.onEvent(WordFormEvent.SaveClicked)
            runCurrent()

            val saved = saved().single()
            assertEquals(Triple("Umweg", "rodeo", PartOfSpeech.NOUN), Triple(saved.term, saved.translation, saved.partOfSpeech))
            assertEquals(WordFormResult.Close, viewModel.uiState.value.result)

            viewModel.onEvent(WordFormEvent.ResultConsumed)
            runCurrent()
            assertNull(viewModel.uiState.value.result)
        }

    @Test
    fun `se puede guardar sin tipo`() =
        runTest {
            val viewModel = collected(filled())
            repeat(2) { viewModel.onEvent(WordFormEvent.PartOfSpeechToggled(PartOfSpeech.NOUN)) }

            viewModel.onEvent(WordFormEvent.SaveClicked)
            runCurrent()

            assertNull(saved().single().partOfSpeech)
        }

    @Test
    fun `mientras se guarda, y despues, no se guarda otra vez ni se cierra antes de tiempo`() =
        runTest {
            val saving = CompletableDeferred<Unit>()
            onAdd = { saving.await() }
            val viewModel = collected(filled())

            repeat(2) { viewModel.onEvent(WordFormEvent.SaveClicked) }
            viewModel.onEvent(WordFormEvent.CloseRequested)
            runCurrent()
            assertEquals(WordFormUiState(canSave = false), viewModel.uiState.value)

            saving.complete(Unit)
            viewModel.onEvent(WordFormEvent.SaveClicked)
            runCurrent()

            assertEquals(1, addings)
            assertEquals(1, saved().size)
            assertEquals(WordFormResult.Close, viewModel.uiState.value.result)
        }

    @Test
    fun `si falla sigue abierto con el texto, avisa y se puede reintentar`() =
        runTest {
            onAdd = { throw IllegalStateException() }
            val viewModel = collected(filled())

            viewModel.onEvent(WordFormEvent.SaveClicked)
            runCurrent()
            assertEquals(WordFormUiState(canSave = true, saveFailed = true), viewModel.uiState.value)
            assertEquals("Umweg", viewModel.termField.text.toString())

            onAdd = {}
            viewModel.onEvent(WordFormEvent.SaveClicked)
            runCurrent()

            assertEquals(1, saved().size)
            assertFalse(viewModel.uiState.value.saveFailed)
        }

    @Test
    fun `cerrar no guarda nada`() =
        runTest {
            val viewModel = collected(filled())

            viewModel.onEvent(WordFormEvent.CloseRequested)
            runCurrent()

            assertEquals(WordFormResult.Close, viewModel.uiState.value.result)
            assertEquals(0, addings)
        }

    @Test
    fun `un duplicado no se guarda, y al cancelar el formulario sigue como estaba`() =
        runTest {
            givenWord(id = "1", term = "umweg", translation = "Rodeo")
            val viewModel = collected(filled())

            viewModel.onEvent(WordFormEvent.SaveClicked)
            runCurrent()

            val dialog = WordFormDialog.Duplicate("1", "umweg", "Rodeo")
            assertEquals(WordFormUiState(canSave = true, dialog = dialog), viewModel.uiState.value)
            assertEquals(0, addings)

            viewModel.onEvent(WordFormEvent.DialogDismissed)
            runCurrent()

            assertEquals(WordFormUiState(canSave = true), viewModel.uiState.value)
            assertEquals("Umweg", viewModel.termField.text.toString())
        }

    @Test
    fun `Editar en el aviso de duplicado pide abrir la palabra que ya estaba`() =
        runTest {
            givenWord(id = "1", term = "Umweg", translation = "rodeo")
            val viewModel = collected(filled())
            viewModel.onEvent(WordFormEvent.SaveClicked)
            runCurrent()

            viewModel.onEvent(WordFormEvent.OpenDuplicateClicked)
            runCurrent()

            assertEquals(WordFormUiState(result = WordFormResult.OpenWord("1")), viewModel.uiState.value)
        }

    @Test
    fun `al editar carga la palabra, sin poder guardar`() =
        runTest {
            givenWord(id = "1", term = "Umweg", translation = "rodeo", partOfSpeech = PartOfSpeech.NOUN)

            val viewModel = collected(viewModel(wordId = "1"))

            assertEquals(WordFormUiState(isEditing = true, partOfSpeech = PartOfSpeech.NOUN), viewModel.uiState.value)
            assertEquals("Umweg", viewModel.termField.text.toString())
            assertEquals("rodeo", viewModel.translationField.text.toString())
        }

    @Test
    fun `si la palabra que se iba a editar ya no existe se cierra`() =
        runTest {
            assertEquals(WordFormResult.Close, collected(viewModel(wordId = "1")).uiState.value.result)
        }

    private suspend fun givenWord(
        id: String,
        term: String,
        translation: String,
        partOfSpeech: PartOfSpeech? = null,
    ) = vocabulary.addWord("guest", newWord(id, "de", term, translation, partOfSpeech, Locale.forLanguageTag("es"), Instant.EPOCH))

    private fun viewModel(wordId: String? = null): WordFormViewModel {
        val accounts = FakeAccountRepository().apply { session.value = guestSession }
        val languages = FakeLanguageRepository().apply { active.value = mapOf("guest" to "de") }
        val repository =
            object : VocabularyRepository by vocabulary {
                override suspend fun addWord(
                    userId: String,
                    word: Word,
                ) {
                    addings++
                    onAdd()
                    vocabulary.addWord(userId, word)
                }
            }
        val reporter = FakeErrorReporter()
        val addWord =
            AddWord(accounts, languages, repository, { Locale.forLanguageTag("es") }, { "id" }, Clock.systemUTC(), reporter)
        return WordFormViewModel(wordId, addWord, GetWord(accounts, repository, reporter), SavedStateHandle())
    }

    private fun filled() =
        viewModel().apply {
            write(termField, "Umweg")
            write(translationField, "rodeo")
        }

    private fun write(
        field: TextFieldState,
        text: String,
    ) {
        field.setTextAndPlaceCursorAtEnd(text)
        Snapshot.sendApplyNotifications()
    }

    private suspend fun saved() = vocabulary.observeWords("guest", "de").first()

    private fun TestScope.collected(viewModel: WordFormViewModel): WordFormViewModel {
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        runCurrent()
        return viewModel
    }
}
