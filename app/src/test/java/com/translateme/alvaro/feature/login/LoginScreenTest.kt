package com.translateme.alvaro.feature.login

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.MainDispatcherRule
import com.translateme.alvaro.domain.account.CheckConnection
import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.account.SignInAsGuest
import com.translateme.alvaro.domain.account.SignInWithGoogle
import com.translateme.alvaro.domain.common.FakeConnectivity
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.ui.components.ProvideAppLayout
import com.translateme.alvaro.ui.theme.AppTheme
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** El nombre de la app en debug, que es la variante de los tests. */
private const val APP_NAME = "TranslateMe Debug"
private const val GOOGLE = "Continuar con Google"
private const val GUEST = "Entrar como invitado"

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-rES-w411dp-h891dp-hdpi")
class LoginScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var state by mutableStateOf(LoginUiState())
    private val events = mutableListOf<LoginEvent>()

    @Test
    fun `muestra el nombre y los dos botones, y cada uno envia su evento`() {
        show()

        compose.onNodeWithText(APP_NAME).assertIsDisplayed()
        compose.onNodeWithText(GOOGLE).assertHeightIsAtLeast(48.dp).performClick()
        compose.onNodeWithText(GUEST).assertHeightIsAtLeast(48.dp).performClick()

        assertEquals(listOf(LoginEvent.GoogleClicked, LoginEvent.GuestClicked), events)
    }

    @Test
    fun `cargando solo se ve una barra de progreso sin texto`() {
        state = LoginUiState(isLoading = true)
        show()

        compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)).assertIsDisplayed()
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).assertCountEquals(0)
        compose.onAllNodes(hasClickAction()).assertCountEquals(0)
    }

    @Test
    fun `cada aviso sale en un snackbar sin accion y se confirma al cerrarse`() {
        show()
        mapOf(
            LoginMessage.NO_CONNECTION to "Necesitas conexión para entrar",
            LoginMessage.NO_GOOGLE_ACCOUNT to "No hay ninguna cuenta de Google en este dispositivo",
            LoginMessage.AUTH_FAILED to "No se ha podido iniciar sesión. Inténtalo de nuevo.",
        ).forEach { (message, text) ->
            events.clear()
            state = LoginUiState(message = message)

            compose.onNodeWithText(text).assertIsDisplayed()
            compose.onAllNodes(hasClickAction()).assertCountEquals(2)
            assertEquals(emptyList<LoginEvent>(), events)

            compose
                .onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss))
                .fetchSemanticsNode()
                .config[SemanticsActions.Dismiss]
                .action!!()
            compose.waitForIdle()
            assertEquals(listOf<LoginEvent>(LoginEvent.MessageConsumed), events)
            state = LoginUiState()
        }
    }

    @Test
    fun `en vertical los botones van debajo del nombre`() {
        show()

        assertTrue(bounds(APP_NAME).bottom <= bounds(GOOGLE).top)
        assertTrue(bounds(GOOGLE).bottom <= bounds(GUEST).top)
    }

    @Test
    @Config(qualifiers = "es-rES-w891dp-h411dp-land-hdpi")
    fun `con poco alto los botones van a la derecha del nombre`() {
        show()

        assertTrue(bounds(APP_NAME).right <= bounds(GOOGLE).left)
        assertEquals(bounds(GOOGLE).left, bounds(GUEST).left)
    }

    @Test
    @Config(qualifiers = "es-rES-w640dp-h200dp-land-hdpi", fontScale = 2f)
    fun `con poco alto y la fuente al 200 se llega a los dos botones con scroll`() {
        show()

        compose.onNodeWithText(GOOGLE).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(GUEST).performScrollTo().assertIsDisplayed()
    }

    private fun bounds(text: String) = compose.onNodeWithText(text).getUnclippedBoundsInRoot()

    private fun show() = compose.setContent { AppTheme { ProvideAppLayout { LoginScreen(state, events::add) } } }
}

/** La pantalla con su ViewModel y una hoja de cuentas simulada. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-rES-w411dp-h891dp-hdpi")
class LoginRouteTest {
    @get:Rule(order = 0)
    val mainDispatcher = MainDispatcherRule()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val repository = FakeAccountRepository()
    private val reporter = FakeErrorReporter()
    private val viewModel =
        LoginViewModel(
            CheckConnection(FakeConnectivity()),
            SignInWithGoogle(repository, reporter),
            SignInAsGuest(repository, reporter),
            reporter,
        )
    private val requests = mutableListOf<CompletableDeferred<LoginEvent>>()

    @Test
    fun `tocar Google dos veces abre una sola hoja, y elegir una cuenta inicia la sesion`() {
        show()

        repeat(2) {
            compose.onNodeWithText(GOOGLE).performClick()
            compose.waitForIdle()
        }
        assertEquals(1, requests.size)

        requests.single().complete(LoginEvent.GoogleCredentialReceived("token"))
        compose.waitForIdle()

        assertEquals(repository.googleSession, repository.session.value)
        compose.onNodeWithText(GOOGLE).assertDoesNotExist()
    }

    @Test
    fun `tocar invitado inicia la sesion sin abrir la hoja de cuentas`() {
        show()

        compose.onNodeWithText(GUEST).performClick()
        compose.waitForIdle()

        assertEquals(repository.guestSession, repository.session.value)
        assertEquals(0, requests.size)
        compose.onNodeWithText(GUEST).assertDoesNotExist()
    }

    @Test
    fun `A3 cancelar la hoja deja el login como estaba y se puede volver a abrir`() {
        show()
        compose.onNodeWithText(GOOGLE).performClick()
        compose.waitForIdle()

        requests.single().complete(LoginEvent.GoogleRequestCancelled)
        compose.waitForIdle()

        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.Dismiss)).assertCountEquals(0)
        compose.onNodeWithText(GOOGLE).assertIsDisplayed().performClick()
        compose.waitForIdle()
        assertEquals(2, requests.size)
    }

    private fun show() =
        compose.setContent {
            AppTheme {
                ProvideAppLayout {
                    LoginRoute(viewModel, requestGoogleAccount = { CompletableDeferred<LoginEvent>().also(requests::add).await() })
                }
            }
        }
}
