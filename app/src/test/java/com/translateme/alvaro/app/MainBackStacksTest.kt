package com.translateme.alvaro.app

import androidx.compose.runtime.mutableStateOf
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.ui.navigation.HomeKey
import com.translateme.alvaro.ui.navigation.PracticeKey
import com.translateme.alvaro.ui.navigation.ProfileKey
import com.translateme.alvaro.ui.navigation.TopLevelKey
import com.translateme.alvaro.ui.navigation.VocabularyKey
import com.translateme.alvaro.ui.navigation.topLevelKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MainBackStacksTest {
    private val backStacks =
        MainBackStacks(
            stacks = topLevelKeys.associateWith { NavBackStack(it) },
            selectedState = mutableStateOf(VocabularyKey),
        )

    @Test
    fun `los destinos van en el orden del mapa de navegacion`() =
        assertEquals(listOf(HomeKey, VocabularyKey, PracticeKey, ProfileKey), topLevelKeys)

    @Test
    fun `atras quita la ultima clave de la pila actual`() {
        backStacks.select(ProfileKey)
        backStacks.open(SettingsKey)

        backStacks.goBack()

        assertEquals(ProfileKey, backStacks.visibleKey)
    }

    @Test
    fun `atras en la raiz de otro destino vuelve a Vocabulario`() {
        listOf<TopLevelKey>(HomeKey, PracticeKey, ProfileKey).forEach { destination ->
            backStacks.select(destination)

            backStacks.goBack()

            assertEquals(VocabularyKey, backStacks.selected)
        }
    }

    @Test
    fun `cambiar de destino conserva la pila del anterior`() {
        backStacks.select(ProfileKey)
        backStacks.open(SettingsKey)

        backStacks.select(HomeKey)
        backStacks.select(ProfileKey)

        assertEquals(SettingsKey, backStacks.visibleKey)
    }

    @Test
    fun `cambiar de destino cierra el formulario de palabra`() {
        backStacks.open(WordFormKey())

        backStacks.select(HomeKey)
        backStacks.select(VocabularyKey)

        assertEquals(VocabularyKey, backStacks.visibleKey)
    }

    @Test
    fun `el boton de idioma cierra el formulario y abre una sola seleccion, que al cerrarse vuelve a Vocabulario`() {
        backStacks.openWord("1")

        backStacks.openLanguagePicker()
        backStacks.openLanguagePicker()

        val stack = backStacks.stacks.getValue(VocabularyKey)
        assertEquals(listOf(VocabularyKey, LanguagePickerKey(isFirstTime = false)), stack.toList())

        backStacks.closeLanguagePicker()
        backStacks.closeLanguagePicker()

        assertEquals(listOf<NavKey>(VocabularyKey), stack.toList())
    }

    @Test
    fun `Añadir abre un solo formulario aunque se toque dos veces`() {
        backStacks.openWordForm()
        backStacks.openWordForm()

        assertEquals(listOf(VocabularyKey, WordFormKey()), backStacks.stacks.getValue(VocabularyKey).toList())
    }

    @Test
    fun `cerrar el formulario dos veces no quita nada mas`() {
        backStacks.openWordForm()

        backStacks.closeWordForm()
        assertEquals(VocabularyKey, backStacks.visibleKey)

        backStacks.select(ProfileKey)
        backStacks.open(SettingsKey)
        backStacks.closeWordForm()
        assertEquals(SettingsKey, backStacks.visibleKey)
    }

    @Test
    fun `Añadir palabras deja Vocabulario en su raiz y abre un formulario vacio`() {
        backStacks.open(SettingsKey)
        backStacks.select(PracticeKey)

        backStacks.addWords()

        assertEquals(VocabularyKey, backStacks.selected)
        assertEquals(listOf(VocabularyKey, WordFormKey()), backStacks.stacks.getValue(VocabularyKey).toList())
        assertEquals(listOf<NavKey>(PracticeKey), backStacks.stacks.getValue(PracticeKey).toList())
    }

    @Test
    fun `tocar los dos modos a la vez abre una sola partida`() {
        backStacks.select(PracticeKey)

        backStacks.openGame(GameMode.SURVIVAL)
        backStacks.openGame(GameMode.TIME_ATTACK)

        assertEquals(listOf(PracticeKey, GameKey(GameMode.SURVIVAL)), backStacks.stacks.getValue(PracticeKey).toList())
    }

    @Test
    fun `cerrar la partida vuelve a Practica, y una segunda vez no hace nada`() {
        backStacks.select(PracticeKey)
        backStacks.openGame(GameMode.SURVIVAL)

        backStacks.closeGame()
        backStacks.closeGame()

        assertEquals(PracticeKey, backStacks.visibleKey)
    }

    @Test
    fun `abrir otra palabra desde el formulario lo sustituye`() {
        backStacks.openWordForm()

        backStacks.replaceWordForm("1")

        assertEquals(listOf(VocabularyKey, WordFormKey("1")), backStacks.stacks.getValue(VocabularyKey).toList())
    }

    @Test
    fun `si el formulario ya se ha cerrado no abre otra palabra`() {
        backStacks.replaceWordForm("1")

        assertEquals(VocabularyKey, backStacks.visibleKey)
    }

    @Test
    fun `tocar una palabra la abre, y con otra abierta la sustituye`() {
        listOf("1", "2", "2").forEach {
            backStacks.openWord(it)

            assertEquals(listOf(VocabularyKey, WordFormKey(it)), backStacks.stacks.getValue(VocabularyKey).toList())
        }
    }

    @Test
    fun `volver a tocar el destino actual no cierra el formulario`() {
        backStacks.open(WordFormKey())

        backStacks.select(VocabularyKey)

        assertEquals(WordFormKey(), backStacks.visibleKey)
    }

    @Test
    fun `la navegacion principal se ve en los destinos y en el formulario`() =
        (topLevelKeys + WordFormKey()).forEach { assertTrue("$it", it.showsMainNavigation) }

    @Test
    fun `la navegacion principal no se ve en la partida, Ajustes, Licencias ni el idioma`() =
        listOf(GameKey(GameMode.SURVIVAL), SettingsKey, LicensesKey, LanguagePickerKey(isFirstTime = false))
            .forEach { assertFalse("$it", it.showsMainNavigation) }
}
