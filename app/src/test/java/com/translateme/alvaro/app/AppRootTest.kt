package com.translateme.alvaro.app

import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavEntry
import androidx.test.espresso.Espresso
import com.translateme.alvaro.ui.theme.AppTheme
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Qué pila se ve con cada estado, con el grafo de Hilt de verdad. */
@RunWith(RobolectricTestRunner::class)
@Config(application = App::class, qualifiers = "es-rES-w411dp-h891dp-hdpi")
class AppRootTest {
    @get:Rule(order = 0)
    val firebase = FirebaseRule()

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private var state: AppUiState by mutableStateOf(AppUiState.SignedOut)

    @Test
    fun `al abrir la app sin sesion se ve el login`() {
        compose.onNodeWithText("Continuar con Google").assertIsDisplayed()
        compose.onNodeWithText("Entrar como invitado").assertIsDisplayed()
        compose.onNodeWithText("Vocabulario").assertDoesNotExist()
    }

    @Test
    fun `al iniciar la sesion el login se sustituye por las cuatro secciones, en Vocabulario`() {
        val activity = compose.activity
        compose.runOnUiThread { activity.setContent { AppTheme { AppRoot(state, activity.userMessages, onVocabularyLeft = {}) } } }
        compose.onNodeWithText("Continuar con Google").assertIsDisplayed()

        state = AppUiState.Ready

        compose.onNodeWithText("Continuar con Google").assertDoesNotExist()
        listOf("Inicio", "Práctica", "Perfil").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNode(hasText("Vocabulario") and isSelected()).assertIsDisplayed()
    }

    @Test
    fun `sin idioma se elige uno, y al elegirlo se abre Vocabulario sin poder volver atras`() {
        val activity = compose.activity
        state = AppUiState.NeedsLanguage
        compose.runOnUiThread { activity.setContent { AppTheme { AppRoot(state, activity.userMessages, onVocabularyLeft = {}) } } }
        compose.onNodeWithText("¿Qué idioma estás aprendiendo?").assertIsDisplayed()
        compose.onNodeWithText("Inicio").assertDoesNotExist()
        compose.onNodeWithContentDescription("Buscar idioma").performTextInput("aleman")
        compose.onNodeWithText("Alemán").assertIsDisplayed()
        compose.onNodeWithText("Francés").assertDoesNotExist()

        state = AppUiState.Ready

        compose.onNodeWithText("¿Qué idioma estás aprendiendo?").assertDoesNotExist()
        compose.onNode(hasText("Vocabulario") and isSelected()).assertIsDisplayed()

        Espresso.pressBackUnconditionally()

        assertTrue(activity.isFinishing)
    }

    /** Aquí no hay sesión, así que la preparación falla sin llamar a nadie. */
    @Test
    fun `mientras se prepara la cuenta no se ve nada mas, y atras sale de la app`() {
        val activity = compose.activity
        state = AppUiState.PreparingAccount
        compose.runOnUiThread { activity.setContent { AppTheme { AppRoot(state, activity.userMessages, onVocabularyLeft = {}) } } }

        compose.waitUntil(timeoutMillis = 10_000) { compose.onAllNodesWithText("Reintentar").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Vocabulario").assertDoesNotExist()
        compose.onNodeWithText("Continuar con Google").assertDoesNotExist()

        Espresso.pressBackUnconditionally()

        assertTrue(activity.isFinishing)
    }

    @Test
    fun `al volver al login el ViewModel es nuevo, pero sobrevive a la rotacion`() {
        var isLoginVisible by mutableStateOf(true)
        val seen = mutableListOf<ViewModel>()

        fun show(activity: MainActivity) =
            activity.setContent {
                if (isLoginVisible) LoginNavigation { key -> NavEntry(key) { seen += viewModel<LoginTestViewModel>() } }
            }
        compose.runOnUiThread { show(compose.activity) }
        compose.waitForIdle()
        val first = seen.last()

        compose.activityRule.scenario.recreate()
        compose.activityRule.scenario.onActivity(::show)
        compose.waitForIdle()
        assertSame(first, seen.last())

        isLoginVisible = false
        compose.waitForIdle()
        isLoginVisible = true
        compose.waitForIdle()
        assertNotSame(first, seen.last())
    }
}

class LoginTestViewModel : ViewModel()
