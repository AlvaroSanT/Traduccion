package com.translateme.alvaro.feature.profile

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.feature.home.HomeScreen
import com.translateme.alvaro.feature.home.HomeUiState
import com.translateme.alvaro.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val MESSAGE = "Aquí verás tus amigos, tus últimas partidas y tus récords."
private const val HOME_MESSAGE = "Aquí verás las novedades de tus amigos."

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-rES-w411dp-h891dp-hdpi")
class ProfileScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var settingsClicks = 0

    @Test
    fun `muestra el mensaje sin titulo y su unica accion es Ajustes`() {
        show()

        compose.onNodeWithText(MESSAGE).assertIsDisplayed()
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).assertCountEquals(1)
        compose.onAllNodes(hasClickAction()).assertCountEquals(1)
        compose.onNodeWithContentDescription("Ajustes").assertIsDisplayed()
    }

    @Test
    fun `el icono de Ajustes esta arriba a la derecha y mide 48 dp`() {
        show()

        val icon =
            compose
                .onNodeWithContentDescription("Ajustes")
                .assertTouchWidthIsEqualTo(48.dp)
                .assertTouchHeightIsEqualTo(48.dp)
                .getUnclippedBoundsInRoot()
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        assertTrue("A la derecha: $icon", root.right - icon.right < 16.dp)
        assertTrue("Arriba: $icon", icon.top < 16.dp)
    }

    @Test
    fun `el mensaje queda a la misma altura que en Inicio`() = assertSameHeightAsHome()

    @Test
    @Config(qualifiers = "es-rES-w891dp-h411dp-land-hdpi")
    fun `con poco alto el mensaje queda a la misma altura que en Inicio`() = assertSameHeightAsHome()

    @Test
    fun `tocar el icono pide abrir Ajustes`() {
        show()

        compose.onNodeWithContentDescription("Ajustes").performClick()

        assertEquals(1, settingsClicks)
    }

    @Test
    fun `TalkBack anuncia el destino`() {
        show()

        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Perfil")).assertExists()
    }

    @Test
    @Config(qualifiers = "es-rES-w640dp-h200dp-land-hdpi", fontScale = 2f)
    fun `con poco alto y la fuente al 200 se llega al mensaje con scroll`() {
        show()

        compose.onNodeWithText(MESSAGE).performScrollTo().assertIsDisplayed()
    }

    private fun assertSameHeightAsHome() {
        var isProfile by mutableStateOf(false)
        compose.setContent {
            AppTheme {
                if (isProfile) {
                    ProfileScreen(ProfileUiState, onSettingsClick = {}, SnackbarHostState())
                } else {
                    HomeScreen(HomeUiState, SnackbarHostState())
                }
            }
        }
        val home = compose.onNodeWithText(HOME_MESSAGE).getUnclippedBoundsInRoot()

        isProfile = true

        val profile = compose.onNodeWithText(MESSAGE).getUnclippedBoundsInRoot()
        assertEquals(home.top.value, profile.top.value, 1f)
        assertEquals(home.bottom.value, profile.bottom.value, 1f)
    }

    private fun show() =
        compose.setContent {
            AppTheme { ProfileScreen(ProfileUiState, onSettingsClick = { settingsClicks++ }, SnackbarHostState()) }
        }
}
