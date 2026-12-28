package com.translateme.alvaro.ui.screen

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.assertTouchWidthIsEqualTo
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Modelo para los tests de comportamiento de una pantalla, sin emulador: contenido, estados desactivados, eventos,
 * TalkBack y áreas de 48 dp. La pantalla es de ejemplo porque la app todavía no tiene ninguna con eventos.
 */
@RunWith(RobolectricTestRunner::class)
class ScreenBehaviorTest {
    @get:Rule
    val compose = createComposeRule()

    private val events = mutableListOf<SampleEvent>()

    @Test
    fun `muestra el contenido del estado`() {
        show(SampleUiState(word = "Umweg", canSave = true))

        compose.onNodeWithText("Umweg").assertIsDisplayed()
        compose.onNodeWithText("Guardar").assertIsEnabled()
    }

    @Test
    fun `con el boton desactivado no sale ningun evento`() {
        show(SampleUiState(word = "", canSave = false))

        compose.onNodeWithText("Guardar").assertIsNotEnabled().performClick()

        assertEquals(emptyList<SampleEvent>(), events)
    }

    @Test
    fun `cada accion envia su evento`() {
        show(SampleUiState(word = "Umweg", canSave = true))

        compose.onNodeWithText("Guardar").performClick()
        compose.onNodeWithContentDescription("Borrar").performClick()

        assertEquals(listOf(SampleEvent.Save, SampleEvent.Delete), events)
    }

    @Test
    fun `el area tactil llega a 48 dp aunque el dibujo sea menor`() {
        show(SampleUiState(word = "Umweg", canSave = true))

        compose
            .onNodeWithContentDescription("Borrar")
            .assertTouchWidthIsEqualTo(48.dp)
            .assertTouchHeightIsEqualTo(48.dp)
    }

    private fun show(state: SampleUiState) = compose.setContent { AppTheme { SampleScreen(state, events::add) } }
}

private data class SampleUiState(
    val word: String,
    val canSave: Boolean,
)

private enum class SampleEvent { Save, Delete }

@Composable
private fun SampleScreen(
    state: SampleUiState,
    onEvent: (SampleEvent) -> Unit,
) {
    Column {
        Text(state.word)
        Button(onClick = { onEvent(SampleEvent.Save) }, enabled = state.canSave) { Text("Guardar") }
        IconButton(
            onClick = { onEvent(SampleEvent.Delete) },
            modifier = Modifier.size(32.dp).semantics { contentDescription = "Borrar" },
        ) {}
    }
}
