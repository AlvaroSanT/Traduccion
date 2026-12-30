package com.translateme.alvaro.feature.settings

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.ui.components.AppScaffold
import com.translateme.alvaro.ui.components.LanguageUi
import com.translateme.alvaro.ui.navigation.ProfileKey
import com.translateme.alvaro.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val LINK = "Vincular con Google"
private const val DELETE = "Borrar vocabulario de Alemán"
private const val LICENSES = "Licencias y atribuciones"

private val GOOGLE_SESSION =
    SettingsUiState(language = LanguageUi("de", "Alemán"), wordCount = 124, versionName = "0.1.0", versionCode = 7)

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-rES-w411dp-h891dp-hdpi")
class SettingsScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<SettingsEvent>()
    private var backClicks = 0
    private var licensesClicks = 0
    private val snackbarHostState = SnackbarHostState()

    @Test
    fun `muestra las secciones Vocabulario, Cuenta y Acerca de`() {
        show(GOOGLE_SESSION)

        listOf("Ajustes", "Vocabulario", "Cuenta", "Acerca de").forEach {
            compose.onNode(hasText(it) and isHeading()).assertIsDisplayed()
        }
        listOf(DELETE, "124 palabras", "Cerrar sesión", "Versión", "0.1.0 (7)", LICENSES).forEach {
            compose.onNodeWithText(it).assertIsDisplayed()
        }
    }

    @Test
    fun `con una sesion de Google no aparece Vincular con Google ni el email`() {
        show(GOOGLE_SESSION)

        compose.onNodeWithText(LINK).assertDoesNotExist()
        compose.onAllNodes(hasText("@", substring = true)).assertCountEquals(0)
    }

    @Test
    fun `un invitado puede vincular su cuenta con Google`() {
        show(GOOGLE_SESSION.copy(isGuest = true))

        compose.onNodeWithText(LINK).performClick()

        assertEquals(listOf(SettingsEvent.LinkGoogleClicked), events)
    }

    @Test
    fun `cada opcion avisa de lo que se ha tocado`() {
        show(GOOGLE_SESSION)

        compose.onNodeWithText(DELETE).performClick()
        compose.onNodeWithText("Cerrar sesión").performClick()
        compose.onNodeWithText(LICENSES).performClick()
        compose.onNodeWithContentDescription("Atrás").performClick()

        assertEquals(listOf(SettingsEvent.DeleteVocabularyClicked, SettingsEvent.SignOutClicked), events)
        assertEquals(1, licensesClicks)
        assertEquals(1, backClicks)
    }

    @Test
    fun `sin palabras no se puede borrar el vocabulario`() {
        show(GOOGLE_SESSION.copy(wordCount = 0))

        compose.onNodeWithText(DELETE).assertIsNotEnabled().performClick()

        assertEquals(emptyList<SettingsEvent>(), events)
        compose.onNodeWithText("Cerrar sesión").assertIsEnabled()
    }

    @Test
    fun `sin idioma activo la opcion de borrar no nombra ninguno`() {
        show(SettingsUiState())

        compose.onNodeWithText("Borrar vocabulario").assertIsNotEnabled()
    }

    @Test
    fun `la confirmacion dice cuantas palabras se borran, en todos los dispositivos, y que no se deshace`() {
        show(GOOGLE_SESSION.copy(dialog = SettingsDialog.DELETE_VOCABULARY))

        compose.onNodeWithText("¿Borrar todo el vocabulario de Alemán?").assertIsDisplayed()
        compose
            .onNodeWithText("Se borrarán 124 palabras y su historial de repaso en todos tus dispositivos. No se puede deshacer.")
            .assertIsDisplayed()
    }

    @Test
    fun `con una sola palabra la confirmacion va en singular`() {
        show(GOOGLE_SESSION.copy(wordCount = 1, dialog = SettingsDialog.DELETE_VOCABULARY))

        compose
            .onNodeWithText("Se borrará 1 palabra y su historial de repaso en todos tus dispositivos. No se puede deshacer.")
            .assertIsDisplayed()
    }

    @Test
    fun `a un invitado la confirmacion no le menciona otros dispositivos`() {
        show(GOOGLE_SESSION.copy(isGuest = true, dialog = SettingsDialog.DELETE_VOCABULARY))

        compose.onNodeWithText("Se borrarán 124 palabras y su historial de repaso. No se puede deshacer.").assertIsDisplayed()
        compose.onAllNodes(hasText("dispositivo", substring = true)).assertCountEquals(0)
    }

    @Test
    fun `la confirmacion se acepta con Borrar y se cierra con Cancelar`() {
        show(GOOGLE_SESSION.copy(dialog = SettingsDialog.DELETE_VOCABULARY))

        compose.onNodeWithText("Borrar").performClick()
        compose.onNodeWithText("Cancelar").performClick()

        assertEquals(listOf(SettingsEvent.DeleteVocabularyConfirmed, SettingsEvent.DialogDismissed), events)
    }

    @Test
    fun `avisa de que el vocabulario se ha borrado, y despues lo da por visto`() =
        assertMessage(SettingsMessage.VOCABULARY_DELETED, "Vocabulario borrado")

    @Test
    fun `avisa si algo falla`() = assertMessage(SettingsMessage.UNEXPECTED_ERROR, "Algo ha fallado. Inténtalo de nuevo.")

    private fun assertMessage(
        message: SettingsMessage,
        text: String,
    ) {
        show(GOOGLE_SESSION.copy(message = message))

        compose.onNodeWithText(text).assertIsDisplayed()
        assertEquals(emptyList<SettingsEvent>(), events)

        compose.mainClock.advanceTimeBy(15_000)
        compose.waitForIdle()

        compose.onNodeWithText(text).assertDoesNotExist()
        assertEquals(listOf(SettingsEvent.MessageConsumed), events)
    }

    @Test
    fun `las filas miden 56 dp como minimo y la flecha 48`() {
        show(GOOGLE_SESSION.copy(isGuest = true))

        val rows = compose.onAllNodes(hasClickAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.Text))
        rows.assertCountEquals(4)
        repeat(4) { rows[it].assertHeightIsAtLeast(56.dp) }
        compose.onNodeWithContentDescription("Atrás").assertTouchWidthIsEqualTo(48.dp).assertTouchHeightIsEqualTo(48.dp)
    }

    @Test
    fun `TalkBack anuncia la pantalla`() {
        show(GOOGLE_SESSION)

        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Ajustes")).assertExists()
    }

    @Test
    @Config(qualifiers = "es-rES-w640dp-h200dp-land-hdpi", fontScale = 2f)
    fun `con poco alto y la fuente al 200 se llega a la ultima opcion con scroll`() {
        show(GOOGLE_SESSION)

        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(LICENSES))

        compose.onNodeWithText(LICENSES).assertIsDisplayed()
    }

    private fun show(state: SettingsUiState) =
        compose.setContent {
            AppTheme {
                AppScaffold(selected = ProfileKey, isNavigationVisible = false, onSelect = {}) {
                    SettingsScreen(
                        state = state,
                        onEvent = events::add,
                        onBackClick = { backClicks++ },
                        onLicensesClick = { licensesClicks++ },
                        snackbarHostState = snackbarHostState,
                    )
                }
            }
        }
}
