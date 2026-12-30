package com.translateme.alvaro.feature.practice

import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.ui.components.ProvideAppLayout
import com.translateme.alvaro.ui.theme.AppTheme
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val SURVIVAL = "Supervivencia"
private const val TIME_ATTACK = "Contrarreloj"
private const val ADD_WORDS = "Añadir palabras"
private const val SHORT = "es-rES-w891dp-h411dp-land-hdpi"
private const val MEDIUM = "es-rES-w800dp-h1280dp-hdpi"
private const val EXPANDED = "es-rES-w1280dp-h800dp-land-hdpi"

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-rES-w411dp-h891dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class PracticeScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val modes = persistentListOf(GameModeUi.Survival(lives = 3), GameModeUi.TimeAttack(initialSeconds = 15, bonusSeconds = 3))
    private val clicks = mutableListOf<Any>()

    @Test
    fun `con palabras pendientes se ve el aviso, que no se puede tocar`() {
        show(dueCount = 12)

        compose.onNodeWithText("Tienes 12 palabras para repasar").assertIsDisplayed().assertHasNoClickAction()
    }

    @Test
    fun `con una pendiente el aviso va en singular`() {
        show(dueCount = 1)

        compose.onNodeWithText("Tienes 1 palabra para repasar").assertIsDisplayed()
    }

    @Test
    fun `sin pendientes no hay aviso`() {
        show(dueCount = 0)

        compose.onNodeWithText("para repasar", substring = true).assertDoesNotExist()
    }

    @Test
    fun `con palabras suficientes cada modo se puede tocar y no falta nada`() {
        show()

        compose.onNodeWithText(SURVIVAL).assertIsEnabled().performClick()
        compose.onNodeWithText(TIME_ATTACK).assertIsEnabled().performClick()

        assertEquals(listOf<Any>(GameMode.SURVIVAL, GameMode.TIME_ATTACK), clicks)
        compose.onNodeWithText("Necesitas", substring = true).assertDoesNotExist()
    }

    @Test
    fun `los modos tienen el mismo color`() {
        show()

        val (survival, timeAttack) = listOf(SURVIVAL, TIME_ATTACK).map { compose.onNodeWithText(it).captureToImage().toPixelMap() }
        // Un punto del fondo, a media altura y junto al borde derecho: ahí no hay icono ni texto.
        assertEquals(survival[survival.width - 20, survival.height / 2], timeAttack[timeAttack.width - 20, timeAttack.height / 2])
    }

    @Test
    fun `cada modo tiene todo su contenido centrado`() {
        show()

        assertContentCentered()
    }

    @Test
    @Config(qualifiers = SHORT)
    fun `en una fila cada modo tambien tiene su contenido centrado`() {
        show()

        assertContentCentered()
    }

    @Test
    fun `los modos y el aviso se ajustan a su contenido`() {
        show(dueCount = 12)

        modeBounds().forEach { assertTrue("Alto del modo: ${it.height}", it.height <= 112.dp) }
        val notice = compose.onNodeWithText("Tienes", substring = true).getUnclippedBoundsInRoot()
        assertTrue("Alto del aviso: ${notice.height}", notice.height <= 40.dp)
    }

    @Test
    fun `el boton de añadir palabras esta siempre, abajo a la derecha`() {
        show()

        val root = compose.onRoot().getUnclippedBoundsInRoot()
        val button =
            compose
                .onNodeWithText(ADD_WORDS)
                .assertIsDisplayed()
                .assertHeightIsAtLeast(56.dp)
                .getUnclippedBoundsInRoot()
        assertEquals("Margen derecho", 16f, (root.right - button.right).value, 1f)
        assertEquals("Margen de abajo", 16f, (root.bottom - button.bottom).value, 1f)
        compose.onNodeWithText(ADD_WORDS).performClick()

        assertEquals(listOf<Any>(ADD_WORDS), clicks)
    }

    @Test
    fun `si falta una palabra los modos no se pueden tocar y se puede añadir`() {
        show(missingWords = 1)

        listOf(SURVIVAL, TIME_ATTACK).forEach {
            compose
                .onNodeWithText(it)
                .assertIsDisplayed()
                .assertIsNotEnabled()
                .performClick()
        }
        compose.onNodeWithText("Necesitas 1 palabra más para jugar").assertIsDisplayed().assertHasNoClickAction()
        compose.onNodeWithText(ADD_WORDS).assertIsDisplayed().performClick()

        assertEquals(listOf<Any>(ADD_WORDS), clicks)
    }

    @Test
    fun `si faltan varias el mensaje va en plural`() {
        show(missingWords = 3)

        compose.onNodeWithText("Necesitas 3 palabras más para jugar").assertExists()
    }

    @Test
    fun `el aviso de que faltan palabras es como el de repasar, encima de los modos`() {
        show(dueCount = 2, missingWords = 1)

        val due = compose.onNodeWithText("Tienes", substring = true).getUnclippedBoundsInRoot()
        val missing = compose.onNodeWithText("Necesitas", substring = true).getUnclippedBoundsInRoot()
        assertEquals(due.left, missing.left)
        assertEquals(due.width, missing.width)
        assertEquals(due.height, missing.height)
        assertTrue(missing.top >= due.bottom)
        assertTrue(missing.bottom <= modeBounds().first().top)
    }

    @Test
    fun `cada modo es un solo boton con su nombre y su descripcion`() {
        show()

        val isButton = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        compose.onNode(hasText(SURVIVAL) and hasText("3 vidas, sin tiempo")).assert(isButton)
        compose.onNode(hasText(TIME_ATTACK) and hasText("15 s y +3 s por acierto")).assert(isButton)
    }

    @Test
    fun `TalkBack anuncia el destino`() {
        show()

        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Práctica")).assertExists()
    }

    @Test
    fun `mientras carga no se ve nada que pueda cambiar`() {
        show(PracticeUiState())

        listOf(SURVIVAL, TIME_ATTACK, ADD_WORDS).forEach { compose.onNodeWithText(it).assertDoesNotExist() }
    }

    @Test
    fun `en COMPACT los modos van uno debajo de otro`() {
        show(dueCount = 12)

        val (survival, timeAttack) = modeBounds()
        assertEquals(survival.left, timeAttack.left)
        assertTrue(timeAttack.top >= survival.bottom)
        assertTrue(compose.onNodeWithText("Tienes", substring = true).getUnclippedBoundsInRoot().bottom <= survival.top)
    }

    @Test
    @Config(qualifiers = SHORT)
    fun `en SHORT los modos van en una fila`() = assertModesInARow()

    @Test
    @Config(qualifiers = MEDIUM)
    fun `en MEDIUM los modos van en una fila`() = assertModesInARow()

    @Test
    @Config(qualifiers = EXPANDED)
    fun `en EXPANDED los modos van en una fila`() = assertModesInARow()

    @Test
    @Config(qualifiers = "es-rES-w640dp-h200dp-land-hdpi", fontScale = 2f)
    fun `con poco alto y la fuente al 200 el boton no tapa el final de los modos`() {
        show(dueCount = 12, missingWords = 1)

        compose.onRoot().performTouchInput { repeat(5) { swipeUp() } }

        val button = compose.onNodeWithText(ADD_WORDS).assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(compose.onNodeWithText(TIME_ATTACK).getUnclippedBoundsInRoot().bottom <= button.top)
    }

    private fun assertModesInARow() {
        show(dueCount = 12)

        val (survival, timeAttack) = modeBounds()
        val notice = compose.onNodeWithText("Tienes", substring = true).getUnclippedBoundsInRoot()
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        assertEquals(survival.top, timeAttack.top)
        assertEquals(survival.height.value, timeAttack.height.value, 1f)
        assertTrue(timeAttack.left >= survival.right)
        assertEquals("A todo el ancho", notice.width.value, (timeAttack.right - survival.left).value, 1f)
        assertEquals("Ancho máximo", 600f, notice.width.value, 1f)
        assertEquals("Centrado", notice.left.value, (root.right - notice.right).value, 1f)
    }

    private fun assertContentCentered() {
        val descriptions = listOf("3 vidas, sin tiempo", "15 s y +3 s por acierto")
        modeBounds().zip(listOf(SURVIVAL, TIME_ATTACK).zip(descriptions)).forEach { (card, texts) ->
            texts.toList().forEach {
                val text = compose.onNodeWithText(it, useUnmergedTree = true).getUnclippedBoundsInRoot()
                assertEquals(it, (card.left + card.right).value / 2, (text.left + text.right).value / 2, 1f)
            }
        }
    }

    private fun modeBounds() =
        listOf(SURVIVAL, TIME_ATTACK).map {
            compose.onNodeWithText(it).assertHeightIsAtLeast(48.dp).getUnclippedBoundsInRoot()
        }

    private fun show(
        dueCount: Int = 0,
        missingWords: Int = 0,
    ) = show(PracticeUiState(isLoading = false, dueCount = dueCount, missingWords = missingWords, modes = modes))

    private fun show(state: PracticeUiState) =
        compose.setContent {
            AppTheme {
                ProvideAppLayout {
                    PracticeScreen(
                        state = state,
                        onModeClick = { clicks += it },
                        onAddWordsClick = { clicks += ADD_WORDS },
                        snackbarHostState = SnackbarHostState(),
                    )
                }
            }
        }
}
