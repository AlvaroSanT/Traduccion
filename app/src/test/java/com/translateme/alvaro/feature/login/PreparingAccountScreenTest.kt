package com.translateme.alvaro.feature.login

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.ui.components.ProvideAppLayout
import com.translateme.alvaro.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-rES-w411dp-h891dp-hdpi")
class PreparingAccountScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private var state: PreparingAccountUiState by mutableStateOf(PreparingAccountUiState.CheckingLanguages)
    private val events = mutableListOf<PreparingAccountEvent>()
    private val progressBar = SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)

    @Test
    fun `consultando los idiomas solo se ve una barra de progreso sin texto`() {
        show()

        compose.onNode(progressBar).assertIsDisplayed()
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).assertCountEquals(0)
    }

    @Test
    fun `bajando el vocabulario se ve Preparando tu cuenta`() {
        state = PreparingAccountUiState.DownloadingVocabulary
        show()

        compose.onNode(progressBar).assertIsDisplayed()
        compose.onNodeWithText("Preparando tu cuenta").assertIsDisplayed()
        compose.onAllNodes(hasClickAction()).assertCountEquals(0)
    }

    @Test
    fun `el error se explica y Reintentar envia su evento`() {
        state = PreparingAccountUiState.Error
        show()

        compose.onNodeWithText("No se ha podido preparar tu cuenta.").assertIsDisplayed()
        compose.onNode(progressBar).assertDoesNotExist()
        compose.onNodeWithText("Reintentar").assertHeightIsAtLeast(48.dp).performClick()

        assertEquals(listOf<PreparingAccountEvent>(PreparingAccountEvent.RetryClicked), events)
    }

    private fun show() = compose.setContent { AppTheme { ProvideAppLayout { PreparingAccountScreen(state, events::add) } } }
}
