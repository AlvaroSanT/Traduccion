package com.translateme.alvaro.feature.vocabulary

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshots.Snapshot
import androidx.lifecycle.SavedStateHandle
import com.translateme.alvaro.MainDispatcherRule
import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.FakeConnectivity
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import com.translateme.alvaro.domain.translation.FailureReason
import com.translateme.alvaro.domain.translation.FakeTranslator
import com.translateme.alvaro.domain.translation.TranslateWord
import com.translateme.alvaro.domain.translation.TranslationCandidate
import com.translateme.alvaro.domain.translation.TranslationResult
import com.translateme.alvaro.domain.translation.TranslationSource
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
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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

private val house = TranslationCandidate("casa", PartOfSpeech.NOUN)
private val home = TranslationCandidate("hogar", PartOfSpeech.NOUN)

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
    private val translator = FakeTranslator { found(house, home) }
    private val onDevice = FakeTranslator()
    private val connectivity = FakeConnectivity()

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

    @Test
    fun `T1 a los 800 ms sin escribir traduce, y la primera candidata queda elegida con su tipo`() =
        runTest {
            val answer = CompletableDeferred<TranslationResult>()
            translator.answer = { answer.await() }
            val viewModel = collected(viewModel())

            write(viewModel.termField, " Haus ")
            advance(799)
            assertEquals(SuggestionsUi.Idle, viewModel.uiState.value.suggestions)
            assertEquals(emptyList<String>(), requests())
            advance(1)
            assertEquals(SuggestionsUi.Loading, viewModel.uiState.value.suggestions)
            assertEquals(listOf("Haus"), requests())

            answer.complete(found(house, home))
            settle()
            val expected = WordFormUiState(partOfSpeech = PartOfSpeech.NOUN, suggestions = candidates(0), canSave = true)
            assertEquals(expected, viewModel.uiState.value)
            assertEquals("casa", viewModel.translation())
        }

    @Test
    fun `Hecho traduce sin esperar y una sola vez`() =
        runTest {
            val viewModel = collected(viewModel())
            viewModel.termField.setTextAndPlaceCursorAtEnd("Haus")

            // Antes de que llegue el aviso de que el texto ha cambiado.
            viewModel.onEvent(WordFormEvent.TermImeDone)
            settle()
            assertEquals(candidates(0), viewModel.uiState.value.suggestions)

            viewModel.onEvent(WordFormEvent.CandidateSelected(1))
            viewModel.onEvent(WordFormEvent.TermImeDone)
            advance(2_000)
            assertEquals(listOf("Haus"), requests())
            assertEquals("hogar", viewModel.translation())
        }

    @Test
    fun `Hecho mientras traduce no cancela ni repite la peticion`() =
        runTest {
            translator.answer = { CompletableDeferred<TranslationResult>().await() }
            val viewModel = collected(viewModel())
            viewModel.termField.setTextAndPlaceCursorAtEnd("Haus")

            repeat(2) { viewModel.onEvent(WordFormEvent.TermImeDone) }
            settle()
            advance(2_000)

            assertEquals(listOf("Haus"), requests())
        }

    @Test
    fun `T10 con un caracter o con 30 traduce, pero no sin texto ni con 31`() =
        runTest {
            val viewModel = collected(viewModel())

            listOf("a", "a".repeat(30)).forEach {
                write(viewModel.termField, it)
                advance(800)
                assertEquals(it, requests().last())
            }
            listOf("a".repeat(31), "  ", "").forEach {
                write(viewModel.termField, it)
                viewModel.onEvent(WordFormEvent.TermImeDone)
                advance(800)
                assertEquals("«$it»", SuggestionsUi.Idle, viewModel.uiState.value.suggestions)
            }
            assertEquals(2, requests().size)
        }

    @Test
    fun `tocar otra candidata cambia la traduccion y el tipo`() =
        runTest {
            translator.answer = { found(house, TranslationCandidate("alojar", PartOfSpeech.VERB)) }
            val viewModel = translated("Haus")

            viewModel.onEvent(WordFormEvent.CandidateSelected(1))
            settle()

            assertEquals("alojar", viewModel.translation())
            assertEquals(PartOfSpeech.VERB, viewModel.uiState.value.partOfSpeech)
            assertEquals(1, viewModel.selectedIndex())
        }

    @Test
    fun `una candidata sin tipo quita el de otra candidata, pero no el que se marco a mano`() =
        runTest {
            translator.answer = { found(house, TranslationCandidate("hogar", null)) }
            val viewModel = translated("Haus")
            assertEquals(PartOfSpeech.NOUN, viewModel.uiState.value.partOfSpeech)

            viewModel.onEvent(WordFormEvent.CandidateSelected(1))
            settle()
            assertNull(viewModel.uiState.value.partOfSpeech)

            viewModel.onEvent(WordFormEvent.PartOfSpeechToggled(PartOfSpeech.VERB))
            viewModel.onEvent(WordFormEvent.CandidateSelected(1))
            settle()
            assertEquals(PartOfSpeech.VERB, viewModel.uiState.value.partOfSpeech)
        }

    @Test
    fun `T8 lo escrito a mano no cambia cuando llegan candidatas, hasta que se toca una`() =
        runTest {
            val viewModel = collected(viewModel())
            write(viewModel.termField, "Haus")
            write(viewModel.translationField, "vivienda")

            advance(800)
            assertEquals(candidates(null), viewModel.uiState.value.suggestions)
            assertEquals("vivienda", viewModel.translation())
            assertNull(viewModel.uiState.value.partOfSpeech)

            viewModel.onEvent(WordFormEvent.CandidateSelected(0))
            settle()
            assertEquals("casa", viewModel.translation())
            assertEquals(candidates(0), viewModel.uiState.value.suggestions)
        }

    @Test
    fun `retocar la traduccion de una candidata la hace manual, aunque se deje como estaba`() =
        runTest {
            val viewModel = translated("Haus")

            write(viewModel.translationField, "casas")
            runCurrent()
            assertEquals(candidates(null), viewModel.uiState.value.suggestions)
            write(viewModel.translationField, "casa")
            translator.answer = { found(home) }
            write(viewModel.termField, "Heim")
            advance(800)

            assertEquals("casa", viewModel.translation())
            assertNull(viewModel.selectedIndex())
        }

    @Test
    fun `si la traduccion vino de una candidata, al cambiar el termino la sustituye la primera nueva`() =
        runTest {
            val viewModel = translated("Haus")
            translator.answer = { found(TranslationCandidate("ratón", null)) }

            write(viewModel.termField, "Maus")
            advance(800)

            assertEquals("ratón", viewModel.translation())
            assertNull(viewModel.uiState.value.partOfSpeech)
        }

    @Test
    fun `la traduccion de una candidata no se puede guardar con otro termino hasta que llegan las suyas`() =
        runTest {
            val viewModel = translated("Haus")
            assertTrue(viewModel.uiState.value.canSave)
            val answer = CompletableDeferred<TranslationResult>()
            translator.answer = { answer.await() }

            write(viewModel.termField, "Hauses")
            for (wait in listOf(0L, 800L)) {
                advance(wait)
                assertFalse("Tras $wait ms", viewModel.uiState.value.canSave)
                viewModel.onEvent(WordFormEvent.SaveClicked)
                settle()
                assertEquals(0, addings)
            }

            // La misma traducción, pero ya es la de este término.
            answer.complete(found(house))
            settle()
            assertTrue(viewModel.uiState.value.canSave)
        }

    @Test
    fun `tocar una candidata del termino anterior no deja guardarla con el nuevo, y volver al anterior si`() =
        runTest {
            val viewModel = translated("Haus")

            write(viewModel.termField, "Maus")
            viewModel.onEvent(WordFormEvent.CandidateSelected(1))
            settle()
            assertFalse(viewModel.uiState.value.canSave)

            write(viewModel.termField, "Haus ")
            settle()
            assertTrue(viewModel.uiState.value.canSave)
        }

    @Test
    fun `la traduccion manual se puede guardar aunque cambie el termino`() =
        runTest {
            val viewModel = translated("Haus")
            write(viewModel.translationField, "vivienda")
            settle()

            write(viewModel.termField, "Hauses")
            settle()

            assertTrue(viewModel.uiState.value.canSave)
        }

    @Test
    fun `T9 seguir escribiendo cancela la peticion y solo cuenta la ultima`() =
        runTest {
            val first = CompletableDeferred<TranslationResult>()
            var cancelled = false
            translator.answer = {
                try {
                    first.await()
                } catch (error: CancellationException) {
                    cancelled = true
                    throw error
                }
            }
            val viewModel = collected(viewModel())
            write(viewModel.termField, "Hau")
            advance(800)

            write(viewModel.termField, "Haus")
            runCurrent()
            assertTrue(cancelled)
            translator.answer = { found(house, home) }
            first.complete(found(TranslationCandidate("golpe", null)))
            settle()
            assertEquals("", viewModel.translation())

            advance(800)
            assertEquals(listOf("Hau", "Haus"), requests())
            assertEquals("casa", viewModel.translation())
        }

    @Test
    fun `al volver al termino que ya estaba traducido no se pide otra vez ni cambia lo elegido`() =
        runTest {
            val viewModel = translated("Haus")
            viewModel.onEvent(WordFormEvent.CandidateSelected(1))
            settle()

            write(viewModel.termField, "Hausx")
            advance(400)
            write(viewModel.termField, "Haus")
            advance(2_000)

            assertEquals(listOf("Haus"), requests())
            assertEquals("hogar", viewModel.translation())
        }

    @Test
    fun `vaciar el termino repliega las sugerencias, tambien mientras traduce`() =
        runTest {
            val viewModel = translated("Haus")
            write(viewModel.termField, "")
            runCurrent()
            assertEquals(SuggestionsUi.Idle, viewModel.uiState.value.suggestions)

            val answer = CompletableDeferred<TranslationResult>()
            translator.answer = { answer.await() }
            write(viewModel.termField, "Haus")
            advance(800)
            assertEquals(SuggestionsUi.Loading, viewModel.uiState.value.suggestions)
            write(viewModel.termField, "")
            answer.complete(found(house))
            advance(800)
            assertEquals(SuggestionsUi.Idle, viewModel.uiState.value.suggestions)
        }

    @Test
    fun `las candidatas de mas de 30 caracteres no se ven, y sin ninguna lo dice y deja libre la traduccion`() =
        runTest {
            val tooLong = TranslationCandidate("a".repeat(31), PartOfSpeech.VERB)
            translator.answer = { found(tooLong, house, home) }
            val viewModel = translated("Haus")
            assertEquals(candidates(0), viewModel.uiState.value.suggestions)

            translator.answer = { found(tooLong) }
            write(viewModel.termField, "Maus")
            advance(800)

            assertEquals(WordFormUiState(suggestions = SuggestionsUi.NotFound), viewModel.uiState.value)
            assertEquals("", viewModel.translation())
        }

    @Test
    fun `si no se puede traducir avisa, no toca lo escrito a mano y Hecho lo reintenta`() =
        runTest {
            translator.answer = { TranslationResult.Failure(FailureReason.UNAVAILABLE) }
            val viewModel = collected(viewModel())
            write(viewModel.translationField, "casa")
            write(viewModel.termField, "Haus")
            advance(800)

            assertEquals(WordFormUiState(suggestions = SuggestionsUi.Error, canSave = true), viewModel.uiState.value)
            assertEquals("casa", viewModel.translation())

            viewModel.onEvent(WordFormEvent.TermImeDone)
            settle()
            assertEquals(2, requests().size)
        }

    @Test
    fun `T2 si el servicio falla se usa el modelo, y la candidata va marcada como sin conexion`() =
        runTest {
            translator.answer = { TranslationResult.Failure(FailureReason.UNAVAILABLE) }
            onDevice.answer = { offline(home) }
            val viewModel = translated("Haus")

            val expected = SuggestionsUi.Candidates(listOf(home).toImmutableList(), selectedIndex = 0, isOffline = true)
            assertEquals(expected, viewModel.uiState.value.suggestions)
            assertEquals("hogar", viewModel.translation())
            assertTrue(viewModel.uiState.value.canSave)
        }

    @Test
    fun `T3 sin conexion se usa el modelo, y al volver la conexion la marca desaparece`() =
        runTest {
            connectivity.connected = false
            onDevice.answer = { offline(home) }
            val viewModel = translated("Heim")
            assertTrue((viewModel.uiState.value.suggestions as SuggestionsUi.Candidates).isOffline)
            assertEquals(emptyList<String>(), requests())

            connectivity.connected = true
            write(viewModel.termField, "Haus")
            advance(800)
            assertEquals(candidates(0), viewModel.uiState.value.suggestions)
        }

    @Test
    fun `T4 sin conexion y sin modelo avisa de que hay que escribirla, y se puede guardar a mano`() =
        runTest {
            connectivity.connected = false
            assertManual(translated("Haus"), SuggestionsUi.ManualOnly)
        }

    @Test
    fun `C2 con conexion, si el servicio falla y no hay modelo el error es generico, y se puede guardar a mano`() =
        runTest {
            translator.answer = { TranslationResult.Failure(FailureReason.UNAVAILABLE) }
            assertManual(translated("Haus"), SuggestionsUi.Error)
        }

    @Test
    fun `T6 si el servicio no encuentra traduccion lo dice, no se usa el modelo y se puede guardar a mano`() =
        runTest {
            translator.answer = { TranslationResult.NotFound }
            assertManual(translated("Haus"), SuggestionsUi.NotFound)
            assertEquals(0, onDevice.requests.size)
        }

    @Test
    fun `si no se puede traducir, la candidata de otro termino se quita`() =
        runTest {
            val viewModel = translated("Haus")
            connectivity.connected = false

            write(viewModel.termField, "Maus")
            advance(800)

            assertEquals(WordFormUiState(suggestions = SuggestionsUi.ManualOnly), viewModel.uiState.value)
            assertEquals("", viewModel.translation())
        }

    @Test
    fun `al editar, cambiar el termino trae candidatas, y la traduccion y el tipo guardados no cambian hasta tocar una`() =
        runTest {
            translator.answer = { found(house, TranslationCandidate("alojar", PartOfSpeech.VERB)) }
            val viewModel = collected(editing())

            write(viewModel.termField, "Haus")
            advance(799)
            assertEquals(emptyList<String>(), requests())
            advance(1)

            assertEquals(listOf("Haus"), requests())
            assertNull(viewModel.selectedIndex())
            assertEquals("rodeo", viewModel.translation())
            assertEquals(PartOfSpeech.NOUN, viewModel.uiState.value.partOfSpeech)
            assertTrue(viewModel.uiState.value.canSave)

            viewModel.onEvent(WordFormEvent.CandidateSelected(1))
            settle()
            assertEquals(1, viewModel.selectedIndex())
            assertEquals("alojar", viewModel.translation())
            assertEquals(PartOfSpeech.VERB, viewModel.uiState.value.partOfSpeech)

            viewModel.onEvent(WordFormEvent.SaveClicked)
            settle()
            assertEquals(listOf("Haus" to "alojar"), saved().map { it.term to it.translation })
        }

    @Test
    fun `al editar, sin cambiar el termino no se traduce, aunque cambie lo demas o se pulse Hecho`() =
        runTest {
            val viewModel = collected(editing())
            advance(2_000)

            write(viewModel.termField, " Umweg ")
            listOf("desvío", "").forEach {
                write(viewModel.translationField, it)
                viewModel.onEvent(WordFormEvent.PartOfSpeechToggled(PartOfSpeech.VERB))
                viewModel.onEvent(WordFormEvent.TermImeDone)
                advance(2_000)
            }

            assertEquals(emptyList<String>(), requests())
            assertEquals(SuggestionsUi.Idle, viewModel.uiState.value.suggestions)
        }

    @Test
    fun `al editar, Hecho traduce el termino cambiado sin esperar`() =
        runTest {
            val viewModel = collected(editing())
            write(viewModel.termField, "Haus")

            viewModel.onEvent(WordFormEvent.TermImeDone)
            settle()

            assertEquals(candidates(null), viewModel.uiState.value.suggestions)
            assertEquals("rodeo", viewModel.translation())
        }

    @Test
    fun `al editar, volver al termino guardado repliega las candidatas del otro y no pide nada`() =
        runTest {
            val viewModel = collected(editing())
            write(viewModel.termField, "Haus")
            advance(800)
            assertEquals(candidates(null), viewModel.uiState.value.suggestions)

            write(viewModel.termField, "Umweg")
            advance(2_000)

            assertEquals(SuggestionsUi.Idle, viewModel.uiState.value.suggestions)
            assertEquals(listOf("Haus"), requests())
            assertEquals("rodeo", viewModel.translation())
        }

    @Test
    fun `al editar, volver al termino guardado con la candidata de otro la sustituye por una suya`() =
        runTest {
            val viewModel = collected(editing())
            write(viewModel.termField, "Haus")
            advance(800)
            viewModel.onEvent(WordFormEvent.CandidateSelected(0))
            settle()
            translator.answer = { found(TranslationCandidate("desvío", PartOfSpeech.NOUN)) }

            write(viewModel.termField, "Umweg")
            settle()
            assertFalse(viewModel.uiState.value.canSave)
            advance(800)

            assertEquals(listOf("Haus", "Umweg"), requests())
            assertEquals("desvío", viewModel.translation())
            assertTrue(viewModel.uiState.value.canSave)
        }

    @Test
    fun `al editar, si no se puede traducir avisa y la traduccion guardada sigue`() =
        runTest {
            val failures =
                listOf(
                    TranslationResult.NotFound to SuggestionsUi.NotFound,
                    TranslationResult.Failure(FailureReason.UNAVAILABLE) to SuggestionsUi.Error,
                )
            val viewModel = collected(editing())
            failures.forEachIndexed { index, (result, message) ->
                translator.answer = { result }
                write(viewModel.termField, "Haus$index")
                advance(800)

                val expected =
                    WordFormUiState(isEditing = true, partOfSpeech = PartOfSpeech.NOUN, suggestions = message, canSave = true)
                assertEquals(expected, viewModel.uiState.value)
                assertEquals("rodeo", viewModel.translation())
            }
        }

    private fun found(vararg candidates: TranslationCandidate) = TranslationResult.Success(TranslationSource.ONLINE, candidates.toList())

    private fun offline(candidate: TranslationCandidate) = TranslationResult.Success(TranslationSource.ON_DEVICE, listOf(candidate))

    /** Se ve [message], la traducción está vacía y al escribirla se guarda. */
    private suspend fun TestScope.assertManual(
        viewModel: WordFormViewModel,
        message: SuggestionsUi,
    ) {
        assertEquals(WordFormUiState(suggestions = message), viewModel.uiState.value)
        assertEquals("", viewModel.translation())

        write(viewModel.translationField, "casa")
        settle()
        assertEquals(WordFormUiState(suggestions = message, canSave = true), viewModel.uiState.value)
        viewModel.onEvent(WordFormEvent.SaveClicked)
        settle()
        assertEquals(listOf("Haus" to "casa"), saved().map { it.term to it.translation })
    }

    private fun candidates(selectedIndex: Int?) = SuggestionsUi.Candidates(listOf(house, home).toImmutableList(), selectedIndex)

    private fun requests() = translator.requests.map { it.text }

    private fun WordFormViewModel.translation() = translationField.text.toString()

    private fun WordFormViewModel.selectedIndex() = (uiState.value.suggestions as SuggestionsUi.Candidates).selectedIndex

    /** Un formulario con las candidatas de [term] a la vista. */
    private fun TestScope.translated(term: String): WordFormViewModel =
        collected(viewModel()).also {
            write(it.termField, term)
            advance(800)
        }

    private fun TestScope.advance(millis: Long) {
        advanceTimeBy(millis)
        settle()
    }

    /** Lo que el ViewModel escribe en los campos también se avisa. */
    private fun TestScope.settle() {
        runCurrent()
        Snapshot.sendApplyNotifications()
        runCurrent()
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
        val getWord = GetWord(accounts, repository, reporter)
        val translateWord =
            TranslateWord(accounts, languages, translator, onDevice, connectivity, { Locale.forLanguageTag("es") }, reporter)
        return WordFormViewModel(wordId, addWord, updateWord, getWord, deleteWord, translateWord, SavedStateHandle())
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
