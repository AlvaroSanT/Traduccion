package com.translateme.alvaro.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.savedstate.compose.serialization.serializers.MutableStateSerializer
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.feature.vocabulary.WordFormEvent
import com.translateme.alvaro.feature.vocabulary.WordFormRequests
import com.translateme.alvaro.ui.navigation.TopLevelKey
import com.translateme.alvaro.ui.navigation.VocabularyKey
import com.translateme.alvaro.ui.navigation.topLevelKeys

/** Una pila por destino principal. La raíz de cada una es su destino y nunca se quita. */
@Stable
class MainBackStacks(
    val stacks: Map<TopLevelKey, NavBackStack<NavKey>>,
    selectedState: MutableState<TopLevelKey>,
) {
    var selected: TopLevelKey by selectedState
        private set

    /** El formulario abierto decide si se puede cerrar: con cambios sin guardar, antes pregunta. */
    val wordFormRequests = WordFormRequests()

    val visibleKey: NavKey
        get() = selectedStack.last()

    /** También con el formulario abierto. */
    val isInVocabulary: Boolean
        get() = visibleKey.let { it == VocabularyKey || it is WordFormKey }

    private val selectedStack: NavBackStack<NavKey>
        get() = stacks.getValue(selected)

    /** Conserva la pila que se deja, salvo el formulario de palabra, que se cierra. */
    fun select(destination: TopLevelKey) {
        if (destination == selected || asksWordForm(WordFormEvent.LeaveRequested(destination))) return
        leaveWordForm(destination)
    }

    /** Cambia de destino sin preguntar al formulario. */
    fun leaveWordForm(destination: TopLevelKey) {
        closeWordForm()
        selected = destination
    }

    fun open(key: NavKey) {
        selectedStack.add(key)
    }

    /** Si ya hay un formulario abierto, no abre otro encima: se lo pide a él. */
    fun openWordForm() {
        if (visibleKey !is WordFormKey) open(WordFormKey()) else asksWordForm(WordFormEvent.OpenOtherRequested(null))
    }

    /** Abre el formulario de una palabra. Si ya hay uno abierto, lo sustituye. */
    fun openWord(wordId: String) {
        if (asksWordForm(WordFormEvent.OpenOtherRequested(wordId))) return
        if (visibleKey is WordFormKey) replaceWordForm(wordId) else open(WordFormKey(wordId))
    }

    /** Cierra antes el formulario: su palabra es del idioma que se deja. Si la selección ya está abierta, no abre otra encima. */
    fun openLanguagePicker() {
        if (!asksWordForm(WordFormEvent.ChangeLanguageRequested)) leaveWordFormForLanguagePicker()
    }

    /** Abre la selección de idioma sin preguntar al formulario. */
    fun leaveWordFormForLanguagePicker() {
        closeWordForm()
        if (visibleKey !is LanguagePickerKey) open(LanguagePickerKey(isFirstTime = false))
    }

    /** Solo si sigue abierta: mientras se va, aún puede volver a pedirlo. */
    fun closeLanguagePicker() {
        if (visibleKey is LanguagePickerKey) removeLast()
    }

    /** Va a Vocabulario, en su raíz, con el formulario de una palabra nueva. */
    fun addWords() {
        select(VocabularyKey)
        while (selectedStack.size > 1) removeLast()
        openWordForm()
    }

    /** Si ya hay una partida abierta, no abre otra encima. */
    fun openGame(mode: GameMode) {
        if (visibleKey !is GameKey) open(GameKey(mode))
    }

    /** Solo si sigue abierta: mientras se va, aún puede volver a pedirlo. */
    fun closeGame() {
        if (visibleKey is GameKey) removeLast()
    }

    /** Cambia el formulario abierto por el de otra palabra, o por uno vacío. Si ya no hay ninguno abierto, no hace nada. */
    fun replaceWordForm(wordId: String?) {
        if (visibleKey is WordFormKey) selectedStack[selectedStack.lastIndex] = WordFormKey(wordId)
    }

    /** Solo si sigue abierto: mientras el sheet se va, aún puede volver a pedirlo. */
    fun closeWordForm() {
        if (visibleKey is WordFormKey) removeLast()
    }

    /** Cierra el formulario si es el de esa palabra. */
    fun closeWord(wordId: String) {
        if (visibleKey == WordFormKey(wordId)) removeLast()
    }

    /** En la raíz de Vocabulario no hace nada: ahí el sistema cierra la app. */
    fun goBack() {
        if (asksWordForm(WordFormEvent.CloseRequested)) return
        if (selectedStack.size > 1) removeLast() else selected = VocabularyKey
    }

    /** Devuelve `false` si no hay ningún formulario a la vista que lo atienda. */
    private fun asksWordForm(event: WordFormEvent) = visibleKey is WordFormKey && wordFormRequests.send(event)

    private fun removeLast() {
        selectedStack.removeAt(selectedStack.lastIndex)
    }
}

/** Las pilas y el destino sobreviven a la rotación y a la muerte del proceso. */
@Composable
fun rememberMainBackStacks(): MainBackStacks {
    val stacks = topLevelKeys.associateWith { destination -> key(destination) { rememberNavBackStack(destination) } }
    val selectedState =
        rememberSerializable(serializer = MutableStateSerializer(TopLevelKey.serializer())) {
            mutableStateOf(VocabularyKey)
        }
    return remember { MainBackStacks(stacks, selectedState) }
}
