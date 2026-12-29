package com.translateme.alvaro.feature.home

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import com.translateme.alvaro.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val MESSAGE = "Aquí verás las novedades de tus amigos."

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-rES-w411dp-h891dp-hdpi")
class HomeScreenTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `solo muestra el mensaje, sin titulo ni acciones`() {
        show()

        compose.onNodeWithText(MESSAGE).assertIsDisplayed()
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).assertCountEquals(1)
        compose.onAllNodes(hasClickAction()).assertCountEquals(0)
    }

    @Test
    fun `TalkBack anuncia el destino`() {
        show()

        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Inicio")).assertExists()
    }

    @Test
    @Config(qualifiers = "es-rES-w640dp-h200dp-land-hdpi", fontScale = 2f)
    fun `con poco alto y la fuente al 200 se llega al mensaje con scroll`() {
        show()

        compose.onNodeWithText(MESSAGE).performScrollTo().assertIsDisplayed()
    }

    private fun show() = compose.setContent { AppTheme { HomeScreen(HomeUiState, SnackbarHostState()) } }
}
