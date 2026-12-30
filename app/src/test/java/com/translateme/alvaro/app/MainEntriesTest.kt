package com.translateme.alvaro.app

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso
import com.translateme.alvaro.ui.theme.AppTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** La app de verdad, con su grafo de Hilt y una sesión simulada: cada destino abre su pantalla con su ViewModel. */
@RunWith(RobolectricTestRunner::class)
@Config(application = App::class, qualifiers = "es-rES-w411dp-h891dp-hdpi")
class MainEntriesTest {
    @get:Rule(order = 0)
    val firebase = FirebaseRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    @Before
    fun signIn() =
        compose.runOnUiThread {
            val activity = compose.activity
            activity.setContent { AppTheme { AppRoot(AppUiState.Ready, activity.userMessages, onVocabularyLeft = {}) } }
        }

    @Test
    fun `tocar Inicio abre su pantalla`() {
        compose.onNodeWithText("Inicio").performClick()

        compose.onNodeWithText("Aquí verás las novedades de tus amigos.").assertIsDisplayed()
    }

    @Test
    fun `tocar Perfil abre su pantalla`() {
        compose.onNodeWithText("Perfil").performClick()

        compose.onNodeWithText("Aquí verás tus amigos, tus últimas partidas y tus récords.").assertIsDisplayed()
    }

    @Test
    fun `el icono de Ajustes los abre sin la navegacion principal y atras vuelve a Perfil`() {
        compose.onNodeWithText("Perfil").performClick()
        compose.onNodeWithContentDescription("Ajustes").performClick()

        compose.onNodeWithText("Ajustes").assertIsDisplayed()
        compose.onNodeWithText("Perfil").assertDoesNotExist()

        Espresso.pressBack()

        compose.onNodeWithText("Perfil").assertIsSelected()
    }

    @Test
    fun `Ajustes tiene sus tres secciones y la version de la app`() {
        openSettings()

        listOf("Vocabulario", "Cuenta", "Acerca de").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithText("0.1.0 (1)").assertIsDisplayed()
        compose.onNodeWithText("Vincular con Google").assertDoesNotExist()
    }

    @Test
    fun `Licencias se abre desde Ajustes y la flecha vuelve`() {
        openSettings()
        compose.onNodeWithText("Licencias y atribuciones").performClick()

        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodesWithText("DeepL").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Tipografía").assertIsDisplayed()

        compose.onNodeWithContentDescription("Atrás").performClick()

        compose.onNodeWithText("Acerca de").assertIsDisplayed()
    }

    private fun openSettings() {
        compose.onNodeWithText("Perfil").performClick()
        compose.onNodeWithContentDescription("Ajustes").performClick()
    }
}
