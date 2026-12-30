package com.translateme.alvaro.feature.game

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.IdleMainLooperRule
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.domain.game.SummaryWordItem
import com.translateme.alvaro.ui.components.ProvideAppLayout
import com.translateme.alvaro.ui.theme.AppTheme
import com.translateme.alvaro.ui.theme.LightAppColors
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val COMPLETED = "¡Has repasado todo tu vocabulario!"
private const val SAVE_FAILED = "No se ha podido guardar tu progreso"

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-rES-w411dp-h891dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GameSummaryScreenTest {
    @get:Rule(order = 0)
    val idleMainLooper = IdleMainLooperRule()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val events = mutableListOf<GameEvent>()
    private var backClicks = 0
    private var state by mutableStateOf(finished())

    @Test
    fun `se ven el modo, la puntuacion y las palabras, primero las falladas`() {
        show(finished(correct = 5, failed = 2))

        listOf("Supervivencia", "5 aciertos", "2 fallos").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        val texts =
            listOf("Falladas", "Fallo 1", "Fallo 2", "Acertadas", "Acierto 1", "Acierto 2", "Acierto 3", "Acierto 4", "Acierto 5")
        texts.forEach { scrollTo(it) }
        scrollTo("5 aciertos")
        assertTrue(bounds("Falladas").top < bounds("Fallo 1").top)
        assertTrue(bounds("Fallo 2").bottom < bounds("Acertadas").top)
        assertTrue(bounds("Acertadas").bottom <= bounds("Acierto 1").top)
    }

    @Test
    fun `cada fila es un solo elemento con el termino, en su idioma, y la traduccion, sin la accion de añadir`() {
        show(finished(correct = 0, failed = 1))

        val row = compose.onNode(hasText("Fallo 1") and hasText("traducción de fallo 1")).assertIsDisplayed()
        val term = row.fetchSemanticsNode().config[SemanticsProperties.Text].first()
        assertEquals(
            LocaleList("de"),
            term.spanStyles
                .single()
                .item.localeList,
        )
        compose.onNodeWithText("Añadir").assertDoesNotExist()
    }

    @Test
    fun `una seccion vacia no se muestra`() {
        show(finished(correct = 1, failed = 0))

        compose.onNodeWithText("0 fallos").assertIsDisplayed()
        compose.onNode(hasText("Acertadas") and isHeading()).assertIsDisplayed()
        compose.onNodeWithText("Falladas").assertDoesNotExist()
    }

    @Test
    fun `sin respuestas se ven los dos ceros, sin secciones`() {
        show(finished(correct = 0, failed = 0))

        compose.onNodeWithText("0 aciertos").assertIsDisplayed()
        compose.onNodeWithText("0 fallos").assertIsDisplayed()
        compose.onNodeWithText("Acertadas").assertDoesNotExist()
        compose.onNodeWithText("Falladas").assertDoesNotExist()
    }

    @Test
    fun `solo si se ha agotado la cola se ve el mensaje de vocabulario completado`() {
        show(finished(isVocabularyCompleted = true))
        compose.onNodeWithText(COMPLETED).assertIsDisplayed()

        state = finished(isVocabularyCompleted = false)
        compose.onNodeWithText(COMPLETED).assertDoesNotExist()
    }

    @Test
    fun `los botones piden jugar otra vez y volver`() {
        show(finished())

        compose.onNodeWithText("Jugar otra vez").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(listOf(GameEvent.PlayAgainClicked), events)
        assertEquals(0, backClicks)

        compose.onNodeWithText("Volver").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(1, backClicks)
    }

    @Test
    fun `sin palabras suficientes, jugar otra vez esta desactivado`() {
        show(finished(canPlayAgain = false))

        compose.onNodeWithText("Jugar otra vez").assertIsNotEnabled().performClick()

        assertEquals(emptyList<GameEvent>(), events)
    }

    @Test
    fun `si falla el guardado sale el aviso, sin tapar los botones, y se quita al guardarse`() {
        show(finished(saveFailed = true))
        compose.onNodeWithText(SAVE_FAILED).assertIsDisplayed()
        assertTrue(bounds(SAVE_FAILED).bottom <= bounds("Jugar otra vez").top)

        compose.onNodeWithText("Reintentar").performClick()
        assertEquals(listOf(GameEvent.RetrySaveClicked), events)

        state = finished(saveFailed = false)
        compose.onNodeWithText(SAVE_FAILED).assertDoesNotExist()
    }

    @Test
    fun `en una columna los botones siguen abajo aunque la lista no quepa`() {
        show(finished(correct = 30))

        assertTrue(bounds("5 fallos").bottom <= bounds("Jugar otra vez").top)
        assertTrue(bounds("Volver").bottom <= compose.onRoot().getUnclippedBoundsInRoot().bottom)
        scrollTo("Acierto 30")
        assertTrue(bounds("Acierto 30").bottom <= bounds("Jugar otra vez").top)
    }

    @Test
    @Config(qualifiers = "es-rES-w891dp-h411dp-land-hdpi")
    fun `en un movil apaisado hay dos columnas`() = assertTwoColumns()

    @Test
    @Config(qualifiers = "es-rES-w1280dp-h800dp-land-hdpi")
    fun `en una tablet apaisada hay dos columnas`() = assertTwoColumns()

    @Test
    @Config(qualifiers = "es-rES-w360dp-h640dp-hdpi", fontScale = 2f)
    fun `con la fuente al 200 se llega a todo`() {
        show(finished(isVocabularyCompleted = true, saveFailed = true))

        listOf("Supervivencia", "5 fallos", COMPLETED, "Falladas", "Acierto 5").forEach(::scrollTo)
        listOf("Jugar otra vez", "Volver", "Reintentar").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
    }

    @Test
    @Config(qualifiers = "es-rES-w891dp-h411dp-land-hdpi")
    fun `en dos columnas la barra de estado va sobre azul y el aviso no se mete bajo la de navegacion`() = assertRespectsInsets()

    @Test
    fun `en una columna la barra de estado va sobre azul y el aviso no se mete bajo la de navegacion`() = assertRespectsInsets()

    private fun assertRespectsInsets() {
        val insets = PaddingValues(start = 30.dp, top = 24.dp, end = 48.dp)
        compose.setContent {
            AppTheme {
                ProvideAppLayout {
                    GameSummaryContent(finished(correct = 30).summary, true, {}, {}, insets) {
                        Box(Modifier.fillMaxWidth().height(40.dp).testTag("aviso"))
                    }
                }
            }
        }
        // También con la cabecera fuera de la vista.
        scrollTo("Acierto 30")

        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val snackbar = compose.onNodeWithTag("aviso").getUnclippedBoundsInRoot()
        assertTrue("$snackbar", snackbar.left >= 30.dp && snackbar.right <= root.right - 48.dp)
        val pixels = compose.onRoot().captureToImage().toPixelMap()
        listOf(2, pixels.width / 2, pixels.width - 3).forEach { x ->
            assertEquals("x = $x", LightAppColors.gameSurface, pixels[x, 2])
        }
    }

    private fun assertTwoColumns() {
        show(finished(correct = 30, saveFailed = true))

        listOf("5 fallos", "Jugar otra vez", "Volver", SAVE_FAILED).forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        scrollTo("Acierto 30")
        listOf("30 aciertos", "5 fallos", "Jugar otra vez", "Volver").forEach { left ->
            listOf("Acierto 30", SAVE_FAILED).forEach { right ->
                assertTrue("$left, $right", bounds(left).right <= bounds(right).left)
            }
        }
        assertTrue(bounds("Acierto 30").bottom <= bounds(SAVE_FAILED).top)
    }

    private fun scrollTo(text: String) {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))
        compose.onNodeWithText(text).assertIsDisplayed()
    }

    private fun bounds(text: String): DpRect = compose.onNodeWithText(text).getUnclippedBoundsInRoot()

    private fun finished(
        correct: Int = 5,
        failed: Int = 5,
        isVocabularyCompleted: Boolean = false,
        canPlayAgain: Boolean = true,
        saveFailed: Boolean = false,
    ) = GameUiState.Finished(
        summary =
            GameSummaryUi(
                mode = GameMode.SURVIVAL,
                correct = (1..correct).map { item("Acierto $it", isCorrect = true) }.toImmutableList(),
                failed = (1..failed).map { item("Fallo $it", isCorrect = false) }.toImmutableList(),
                isVocabularyCompleted = isVocabularyCompleted,
            ),
        canPlayAgain = canPlayAgain,
        saveFailed = saveFailed,
    )

    private fun item(
        term: String,
        isCorrect: Boolean,
    ) = SummaryWordItem(term, "traducción de ${term.lowercase()}", "de", isCorrect, ownerId = "guest", isInMyVocabulary = true)

    private fun show(initial: GameUiState.Finished) {
        state = initial
        compose.setContent {
            AppTheme {
                ProvideAppLayout { GameScreen(state, { events += it }, onBackClick = { backClicks++ }, SnackbarHostState()) }
            }
        }
    }
}
