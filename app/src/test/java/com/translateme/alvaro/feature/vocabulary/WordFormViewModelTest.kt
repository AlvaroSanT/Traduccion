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
import com.translateme.alvaro.domain.vocabulary.DeleteWord
import com.translateme.alvaro.domain.vocabulary.FakeVocabularyRepository
import com.translateme.alvaro.domain.vocabulary.GetWord
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import com.translateme.alvaro.domain.vocabulary.UpdateWord
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import com.translateme.alvaro.domain.vocabulary.Word
import com.translateme.alvaro.domain.vocabulary.newWord
import com.translateme.alvaro.ui.navigation.HomeKey
import com.translateme.alvaro.ui.navigation.TopLevelKey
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

    /** Lo que pasa antes de guardar los cambios de una palabra. */
    private var onUpdate: suspend () -> Unit = {}
    private var onDelete: suspend () -> Unit = {}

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
            viewModel.onEvent(WordFormEvent.DiscardConfirmed)
            runCurrent()

            assertEquals(WordFormResult.Close, viewModel.uiState.value.result)
            assertEquals(0, addings)
        }

    @Test
    fun `cerrar sin nada escrito no pregunta`() =
        runTest {
            val viewModel = collected(viewModel())

            viewModel.onEvent(WordFormEvent.CloseRequested)
            runCurrent()

            assertEquals(WordFormUiState(result = WordFormResult.Close), viewModel.uiState.value)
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

    @Test
    fun `al editar, Guardar solo se activa si hay cambios y son validos`() =
        runTest {
            val viewModel = collected(editing())

            listOf(viewModel.termField to "Umweg", viewModel.translationField to "rodeo").forEach { (field, original) ->
                listOf("otro" to true, "" to false, "a".repeat(31) to false, " $original " to false, original to false)
                    .forEach { (text, canSave) ->
                        write(field, text)
                        assertEquals("«$text» en vez de «$original»", canSave, viewModel.uiState.value.canSave)
                    }
            }

            listOf(PartOfSpeech.VERB to true, PartOfSpeech.VERB to true, PartOfSpeech.NOUN to false, PartOfSpeech.NOUN to true)
                .forEach { (type, canSave) ->
                    viewModel.onEvent(WordFormEvent.PartOfSpeechToggled(type))
                    runCurrent()
                    assertEquals("${viewModel.uiState.value.partOfSpeech}", canSave, viewModel.uiState.value.canSave)
                }
        }

    @Test
    fun `al editar, guardar cambia la palabra, no añade otra, y pide cerrar`() =
        runTest {
            val viewModel = collected(editing())
            write(viewModel.translationField, "desvío")

            viewModel.onEvent(WordFormEvent.SaveClicked)
            runCurrent()

            val saved = saved().single()
            assertEquals(listOf("1", "Umweg", "desvío", PartOfSpeech.NOUN), saved.run { listOf(id, term, translation, partOfSpeech) })
            assertEquals(0, addings)
            assertEquals(WordFormResult.Close, viewModel.uiState.value.result)
            assertFalse(viewModel.uiState.value.canSave)
        }

    @Test
    fun `al editar, si coincide con otra palabra avisa y no guarda`() =
        runTest {
            givenWord(id = "2", term = "Umweg", translation = "desvío")
            val viewModel = collected(editing())
            write(viewModel.translationField, "Desvío")

            viewModel.onEvent(WordFormEvent.SaveClicked)
            runCurrent()

            assertEquals(WordFormDialog.Duplicate("2", "Umweg", "desvío"), viewModel.uiState.value.dialog)
            assertEquals(setOf("rodeo", "desvío"), saved().map { it.translation }.toSet())

            viewModel.onEvent(WordFormEvent.OpenDuplicateClicked)
            runCurrent()
            assertEquals(WordFormResult.OpenWord("2"), viewModel.uiState.value.result)
        }

    @Test
    fun `si al guardar la palabra ya se habia borrado, lo dice y no la vuelve a crear`() =
        runTest {
            val viewModel = collected(editing())
            write(viewModel.translationField, "desvío")
            vocabulary.deleteWord("1")

            viewModel.onEvent(WordFormEvent.SaveClicked)
            runCurrent()

            assertEquals(WordFormResult.WordDeleted, viewModel.uiState.value.result)
            assertEquals(emptyList<Word>(), saved())
        }

    @Test
    fun `al editar, si falla sigue abierto con los cambios y se puede reintentar`() =
        runTest {
            onUpdate = { throw IllegalStateException() }
            val viewModel = collected(editing())
            write(viewModel.translationField, "desvío")

            viewModel.onEvent(WordFormEvent.SaveClicked)
            runCurrent()

            val expected = WordFormUiState(isEditing = true, partOfSpeech = PartOfSpeech.NOUN, canSave = true, saveFailed = true)
            assertEquals(expected, viewModel.uiState.value)
            assertEquals("desvío", viewModel.translationField.text.toString())
        }

    @Test
    fun `Borrar deja el borrado pendiente y pide cerrar, aunque haya cambios sin guardar`() =
        runTest {
            val viewModel = collected(editing())
            write(viewModel.translationField, "desvío")

            viewModel.onEvent(WordFormEvent.DeleteClicked)
            runCurrent()

            assertEquals(WordFormResult.Close, viewModel.uiState.value.result)
            assertFalse(viewModel.uiState.value.canSave)
            assertEquals(emptyList<Word>(), saved())
            vocabulary.undoDeletions("guest")
            assertEquals(listOf("rodeo"), saved().map { it.translation })
        }

    @Test
    fun `mientras se borra no se guarda ni se borra otra vez, y si falla avisa y sigue abierto`() =
        runTest {
            val deleting = CompletableDeferred<Unit>()
            var deletions = 0
            onDelete = {
                deletions++
                deleting.await()
                throw IllegalStateException()
            }
            val viewModel = collected(editing())
            write(viewModel.translationField, "desvío")

            repeat(2) { viewModel.onEvent(WordFormEvent.DeleteClicked) }
            viewModel.onEvent(WordFormEvent.SaveClicked)
            runCurrent()
            assertFalse(viewModel.uiState.value.canSave)
            assertEquals(1, deletions)

            deleting.complete(Unit)
            runCurrent()
            val expected = WordFormUiState(isEditing = true, partOfSpeech = PartOfSpeech.NOUN, canSave = true, saveFailed = true)
            assertEquals(expected, viewModel.uiState.value)
            assertEquals(listOf("rodeo"), saved().map { it.translation })
        }

    @Test
    fun `con texto en una palabra nueva pregunta antes de salir, y solo sale al descartar`() =
        runTest {
            exits(HomeKey, wordId = "1").forEach { (request, result) ->
                val viewModel = collected(viewModel())
                write(viewModel.translationField, "rodeo")

                viewModel.onEvent(request)
                runCurrent()
                assertEquals(WordFormUiState(dialog = WordFormDialog.DiscardChanges), viewModel.uiState.value)

                viewModel.onEvent(WordFormEvent.DialogDismissed)
                viewModel.onEvent(WordFormEvent.DiscardConfirmed)
                runCurrent()
                assertEquals("Seguir editando olvida lo que se había pedido", WordFormUiState(), viewModel.uiState.value)
                assertEquals("rodeo", viewModel.translationField.text.toString())

                viewModel.onEvent(request)
                viewModel.onEvent(WordFormEvent.DiscardConfirmed)
                runCurrent()
                assertEquals(WordFormUiState(result = result), viewModel.uiState.value)
            }
            assertEquals(0, addings)
        }

    @Test
    fun `sin cambios sale sin preguntar`() =
        runTest {
            givenWord(id = "1", term = "Umweg", translation = "rodeo", partOfSpeech = PartOfSpeech.NOUN)
            listOf(null, "1").forEach { wordId ->
                exits(HomeKey, wordId = "2").forEach { (request, result) ->
                    val viewModel = collected(viewModel(wordId))
                    // Los espacios no se guardan, así que no son un cambio.
                    write(viewModel.termField, viewModel.termField.text.toString() + " ")

                    viewModel.onEvent(request)
                    runCurrent()

                    assertNull(viewModel.uiState.value.dialog)
                    assertEquals(result, viewModel.uiState.value.result)
                }
            }
        }

    @Test
    fun `al editar, cambiar un campo o el tipo hace que pregunte, y volver a dejarlo igual no`() =
        runTest {
            val viewModel = collected(editing())
            val toggle = WordFormEvent.PartOfSpeechToggled(PartOfSpeech.NOUN)

            fun assertAsks(change: String) {
                viewModel.onEvent(WordFormEvent.CloseRequested)
                runCurrent()
                assertEquals(change, WordFormDialog.DiscardChanges, viewModel.uiState.value.dialog)
                viewModel.onEvent(WordFormEvent.DialogDismissed)
            }

            write(viewModel.termField, "")
            assertAsks("término")
            write(viewModel.termField, "Umweg")

            write(viewModel.translationField, "desvío")
            assertAsks("traducción")
            write(viewModel.translationField, "rodeo")

            viewModel.onEvent(toggle)
            assertAsks("tipo")
            viewModel.onEvent(toggle)

            viewModel.onEvent(WordFormEvent.CloseRequested)
            runCurrent()
            assertEquals(WordFormResult.Close, viewModel.uiState.value.result)
        }

    @Test
    fun `pedir la misma palabra que ya esta abierta no hace nada`() =
        runTest {
            val viewModel = collected(editing())
            write(viewModel.translationField, "desvío")
            val before = viewModel.uiState.value

            viewModel.onEvent(WordFormEvent.OpenOtherRequested("1"))
            runCurrent()

            assertEquals(before, viewModel.uiState.value)
        }

    @Test
    fun `descartar una palabra nueva para añadir otra vacia el mismo formulario`() =
        runTest {
            val viewModel = collected(filled())
            viewModel.onEvent(WordFormEvent.PartOfSpeechToggled(PartOfSpeech.NOUN))

            viewModel.onEvent(WordFormEvent.OpenOtherRequested(null))
            runCurrent()
            assertEquals(WordFormDialog.DiscardChanges, viewModel.uiState.value.dialog)
            viewModel.onEvent(WordFormEvent.DiscardConfirmed)
            Snapshot.sendApplyNotifications()
            runCurrent()

            assertEquals(WordFormUiState(clearedCount = 1), viewModel.uiState.value)
            assertEquals("", viewModel.termField.text.toString())
            assertEquals("", viewModel.translationField.text.toString())
        }

    @Test
    fun `tras descartar ya no se puede guardar`() =
        runTest {
            val viewModel = collected(filled())

            viewModel.onEvent(WordFormEvent.CloseRequested)
            viewModel.onEvent(WordFormEvent.DiscardConfirmed)
            viewModel.onEvent(WordFormEvent.SaveClicked)
            runCurrent()

            assertEquals(WordFormUiState(result = WordFormResult.Close), viewModel.uiState.value)
            assertEquals(0, addings)
        }

    /** Todo lo que se puede pedir con el formulario abierto y en qué acaba. */
    private fun exits(
        destination: TopLevelKey,
        wordId: String,
    ) = listOf(
        WordFormEvent.CloseRequested to WordFormResult.Close,
        WordFormEvent.OpenOtherRequested(wordId) to WordFormResult.OpenWord(wordId),
        WordFormEvent.LeaveRequested(destination) to WordFormResult.Leave(destination),
        WordFormEvent.ChangeLanguageRequested to WordFormResult.ChangeLanguage,
    )

    private suspend fun editing(): WordFormViewModel {
        givenWord(id = "1", term = "Umweg", translation = "rodeo", partOfSpeech = PartOfSpeech.NOUN)
        return viewModel(wordId = "1")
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

                override suspend fun updateWord(
                    userId: String,
                    word: Word,
                ): Boolean {
                    onUpdate()
                    return vocabulary.updateWord(userId, word)
                }

                override suspend fun markForDeletion(
                    userId: String,
                    id: String,
                    now: Instant,
                ) {
                    onDelete()
                    vocabulary.markForDeletion(userId, id, now)
                }
            }
        val reporter = FakeErrorReporter()
        val addWord =
            AddWord(accounts, languages, repository, { Locale.forLanguageTag("es") }, { "id" }, Clock.systemUTC(), reporter)
        val updateWord = UpdateWord(accounts, repository, { Locale.forLanguageTag("es") }, Clock.systemUTC(), reporter)
        val deleteWord = DeleteWord(accounts, repository, Clock.systemUTC(), reporter)
        return WordFormViewModel(wordId, addWord, updateWord, GetWord(accounts, repository, reporter), deleteWord, SavedStateHandle())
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
