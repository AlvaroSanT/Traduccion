package com.translateme.alvaro.app

import android.os.Bundle
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.AccessibilityAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.translateme.alvaro.ui.components.AppLayout
import com.translateme.alvaro.ui.components.LocalAppLayout
import com.translateme.alvaro.ui.navigation.HomeKey
import com.translateme.alvaro.ui.navigation.OnCloseRequest
import com.translateme.alvaro.ui.navigation.VocabularyKey
import com.translateme.alvaro.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import java.time.Duration

private const val EMPTY_DETAIL = "Select a word or add a new one"
private const val PHONE = "en-w411dp-h891dp-mdpi"
private const val TABLET = "en-w1280dp-h800dp-land-mdpi"

/** `WordFormKey` como panel o como sheet, con pantallas de prueba. En `mdpi`, un píxel es un dp. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = PHONE)
class WordFormScenesTest {
    @get:Rule
    val compose = createComposeRule()

    private val backStack = NavBackStack<NavKey>(VocabularyKey)
    private var layout by mutableStateOf(AppLayout.COMPACT)
    private var isListEmpty by mutableStateOf(false)
    private var formHeight by mutableStateOf(300.dp)
    private var closeRequests = 0

    /** Lo que hace el formulario cuando le piden cerrarse. Nulo: no lo gestiona. */
    private var onCloseRequest: (() -> Unit)? = null

    @Test
    @Config(qualifiers = "en-w840dp-h480dp-land-mdpi")
    fun `desde 840 x 480 dp el formulario es un panel junto a la lista`() {
        showApp()

        assertPanel()
    }

    @Test
    @Config(qualifiers = "en-w839dp-h480dp-land-mdpi")
    fun `con 839 dp de ancho el formulario es un sheet sobre Vocabulario`() {
        showApp()

        assertSheet()
    }

    @Test
    @Config(qualifiers = "en-w840dp-h479dp-land-mdpi")
    fun `con 479 dp de alto el formulario es un sheet sobre Vocabulario`() {
        showApp()

        assertSheet()
    }

    @Test
    fun `en un movil en vertical el formulario es un sheet sobre Vocabulario`() {
        showApp()

        assertSheet()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `la lista ocupa el 40 por ciento y el panel el resto`() {
        show(AppLayout.EXPANDED)

        val list = compose.onNodeWithTag("list").getUnclippedBoundsInRoot()
        assertClose(1280.dp * 0.4f, list.width)
        assertTrue(compose.onNodeWithTag("form").getUnclippedBoundsInRoot().left >= list.right)
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `sin formulario el panel invita a elegir una palabra`() {
        show(AppLayout.EXPANDED, isFormOpen = false)
        compose.onNodeWithText(EMPTY_DETAIL).assertIsDisplayed()

        openForm()

        compose.onNodeWithText(EMPTY_DETAIL).assertDoesNotExist()
        compose.onNodeWithTag("form").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `con el vocabulario vacio la lista ocupa todo hasta que se abre el formulario`() {
        isListEmpty = true
        show(AppLayout.EXPANDED, isFormOpen = false)
        compose.onNodeWithText(EMPTY_DETAIL).assertDoesNotExist()
        assertClose(1280.dp, compose.onNodeWithTag("list").getUnclippedBoundsInRoot().width)

        openForm()

        assertClose(1280.dp * 0.4f, compose.onNodeWithTag("list").getUnclippedBoundsInRoot().width)
        compose.onNodeWithTag("form").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `los demas destinos ocupan un solo panel`() {
        show(AppLayout.EXPANDED, isFormOpen = false)

        compose.runOnIdle { backStack.add(HomeKey) }

        compose.onNodeWithTag("screen HomeKey").assertIsDisplayed()
        compose.onNodeWithTag("list").assertDoesNotExist()
        compose.onNodeWithText(EMPTY_DETAIL).assertDoesNotExist()
    }

    @Test
    @Config(qualifiers = TABLET)
    fun `el texto se conserva al pasar de panel a sheet y al reves`() {
        show(AppLayout.EXPANDED)
        compose.onNodeWithTag("form").performTextInput("Umweg")

        compose.runOnIdle { layout = AppLayout.MEDIUM }
        compose.onNodeWithTag("form").assertTextEquals("Umweg")
        compose.onNode(formInSheet).assertIsDisplayed()

        compose.runOnIdle { layout = AppLayout.EXPANDED }
        compose.onNodeWithTag("form").assertTextEquals("Umweg").assertIsDisplayed()
        compose.onNode(formInSheet).assertDoesNotExist()
    }

    @Test
    fun `el texto se conserva cuando el sistema recrea la pantalla con otro tamano`() {
        val controller = Robolectric.buildActivity(FormActivity::class.java).setup()
        settle()
        controller.get().field.setTextAndPlaceCursorAtEnd("Umweg")
        settle()
        assertTrue("Sheet", isSheetShowing())

        listOf(TABLET to false, "en-w891dp-h411dp-land-mdpi" to true, PHONE to true, TABLET to false).forEach { (qualifiers, isSheet) ->
            RuntimeEnvironment.setQualifiers(qualifiers)
            controller.recreate()
            settle()

            assertEquals(
                qualifiers,
                "Umweg",
                controller
                    .get()
                    .field.text
                    .toString(),
            )
            assertEquals(qualifiers, isSheet, isSheetShowing())
        }
    }

    @Test
    fun `deslizar el sheet pide cerrar una sola vez y lo deja abierto`() {
        onCloseRequest = {}
        show()
        val top = formTop()

        swipeSheetDown()

        assertEquals(1, closeRequests)
        assertStillOpenAt(top)
    }

    @Test
    fun `arrastrar sin soltar, o volver arriba, no pide cerrar`() {
        onCloseRequest = {}
        show()
        val top = formTop()

        compose.onNode(formInSheet).performTouchInput {
            down(center)
            repeat(10) { moveBy(Offset(0f, 28f), delayMillis = 50) }
        }
        compose.waitForIdle()
        assertEquals("Aún con el dedo puesto", 0, closeRequests)

        compose.onNode(formInSheet).performTouchInput {
            repeat(10) { moveBy(Offset(0f, -28f), delayMillis = 50) }
            advanceEventTime(500)
            up()
        }

        assertEquals(0, closeRequests)
        assertStillOpenAt(top)
    }

    @Test
    fun `tocar fuera, atras y TalkBack piden cerrar y lo dejan abierto`() {
        onCloseRequest = {}
        show()
        val top = formTop()

        compose.onNodeWithContentDescription("Close sheet").performTouchInput { click(topCenter) }
        compose.waitForIdle()
        assertEquals("Tocar fuera", 1, closeRequests)

        back()
        assertEquals("Atrás", 2, closeRequests)

        handleAction(SemanticsActions.Dismiss)
        assertEquals("TalkBack", 3, closeRequests)
        assertStillOpenAt(top)
    }

    @Test
    fun `atras pide cerrar tambien con el sheet abierto del todo`() {
        formHeight = 700.dp
        onCloseRequest = {}
        show()
        val half = formTop()
        handleAction(SemanticsActions.Expand)
        assertTrue("Abierto del todo", formTop() < half)
        val top = formTop()

        back()

        assertEquals(1, closeRequests)
        assertStillOpenAt(top)
    }

    @Test
    fun `si el formulario acepta, el sheet se cierra`() {
        onCloseRequest = { backStack.removeAt(backStack.lastIndex) }
        show()

        swipeSheetDown()

        assertEquals(listOf<NavKey>(VocabularyKey), backStack.toList())
        assertClosed()
    }

    @Test
    fun `un formulario que no gestiona el cierre se cierra`() {
        show()

        swipeSheetDown()

        assertEquals(listOf<NavKey>(VocabularyKey), backStack.toList())
        assertClosed()
    }

    @Test
    fun `el cierre se anima antes de retirar el sheet y se puede volver a abrir`() {
        show()
        compose.mainClock.autoAdvance = false

        compose.runOnUiThread { backStack.removeAt(backStack.lastIndex) }
        repeat(3) { compose.mainClock.advanceTimeByFrame() }
        compose.onNodeWithTag("form").assertExists()

        compose.mainClock.autoAdvance = true
        assertClosed()
        openForm()
        compose.onNode(formInSheet).assertIsDisplayed()
    }

    @Test
    fun `un contenido alto abre el sheet a media altura`() {
        formHeight = 700.dp
        show()

        assertTrue("${formTop()}", formTop() > 891.dp / 2)
    }

    @Test
    @Config(qualifiers = "en-w891dp-h411dp-land-mdpi")
    fun `en un movil en horizontal el sheet se abre del todo, sin tirador y hasta 760 dp`() {
        formHeight = 380.dp
        show(AppLayout.SHORT)

        assertTrue("${formTop()}", formTop() < 411.dp / 4)
        compose.onNodeWithContentDescription("Drag handle").assertDoesNotExist()
        assertClose(760.dp, compose.onNodeWithTag("form").getUnclippedBoundsInRoot().width)
    }

    private val formInSheet = hasTestTag("form") and hasAnyAncestor(isDialog())

    /** La app de verdad, con el tamaño de la ventana de prueba. */
    private fun showApp() {
        compose.setContent {
            AppTheme {
                val backStacks = rememberMainBackStacks()
                LaunchedEffect(Unit) { backStacks.open(WordFormKey()) }
                MainNavigation(UserMessages(), backStacks, entryProvider = { key, _ -> entry(key) })
            }
        }
        compose.waitForIdle()
    }

    /** Solo las escenas: el layout cambia sin recrear la pantalla. */
    private fun show(
        initialLayout: AppLayout = AppLayout.COMPACT,
        isFormOpen: Boolean = true,
    ) {
        layout = initialLayout
        if (isFormOpen) backStack.add(WordFormKey())
        compose.setContent {
            AppTheme {
                CompositionLocalProvider(LocalAppLayout provides layout) {
                    NavDisplay(
                        entries =
                            rememberDecoratedNavEntries(
                                backStack = backStack,
                                entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator()),
                                entryProvider = ::entry,
                            ),
                        sceneStrategies = listOf(TwoPaneSceneStrategy(layout) { isListEmpty }, BottomSheetSceneStrategy(layout)),
                        onBack = { backStack.removeAt(backStack.lastIndex) },
                    )
                }
            }
        }
        compose.waitForIdle()
    }

    private fun entry(key: NavKey): NavEntry<NavKey> =
        when (key) {
            VocabularyKey -> {
                NavEntry(key, metadata = TwoPaneSceneStrategy.list()) { Box(Modifier.fillMaxSize().testTag("list")) }
            }

            is WordFormKey -> {
                NavEntry(key, metadata = TwoPaneSceneStrategy.detail() + BottomSheetSceneStrategy.bottomSheet()) {
                    onCloseRequest?.let { action ->
                        OnCloseRequest {
                            closeRequests++
                            action()
                        }
                    }
                    BasicTextField(rememberTextFieldState(), Modifier.fillMaxWidth().height(formHeight).testTag("form"))
                }
            }

            else -> {
                NavEntry(key) { Box(Modifier.fillMaxSize().testTag("screen $key")) { Text("$key") } }
            }
        }

    private fun openForm() {
        compose.runOnIdle { backStack.add(WordFormKey()) }
        compose.waitForIdle()
    }

    private fun swipeSheetDown() {
        compose.onNode(formInSheet).performTouchInput { swipeDown(startY = top + 10, endY = top + 290) }
        compose.waitForIdle()
    }

    private fun back() {
        compose.runOnUiThread { (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    /** Las acciones de TalkBack sobre el tirador. */
    private fun handleAction(action: SemanticsPropertyKey<AccessibilityAction<() -> Boolean>>) {
        compose.onNode(SemanticsMatcher.keyIsDefined(action)).performSemanticsAction(action)
        compose.waitForIdle()
    }

    private fun formTop(): Dp = compose.onNode(formInSheet).getUnclippedBoundsInRoot().top

    private fun assertPanel() {
        val list = compose.onNodeWithTag("list").assertIsDisplayed().getUnclippedBoundsInRoot()
        val form = compose.onNodeWithTag("form").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("$form a la derecha de $list", form.left >= list.right)
        compose.onNode(formInSheet).assertDoesNotExist()
    }

    private fun assertSheet() {
        compose.onNodeWithTag("list").assertIsDisplayed()
        compose.onNode(formInSheet).assertIsDisplayed()
    }

    private fun assertStillOpenAt(top: Dp) {
        compose.onNode(formInSheet).assertIsDisplayed()
        assertClose(top, formTop())
    }

    private fun assertClosed() {
        compose.onNodeWithTag("form").assertDoesNotExist()
        compose.onNode(isDialog()).assertDoesNotExist()
        compose.onNodeWithTag("list").assertIsDisplayed()
    }

    private fun assertClose(
        expected: Dp,
        actual: Dp,
    ) = assertEquals(expected.value, actual.value, 1f)

    private fun isSheetShowing() = ShadowDialog.getLatestDialog()?.isShowing == true

    private fun settle() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))
}

/** Aparte de la regla de Compose, que no puede recrear su `Activity`. */
class FormActivity : ComponentActivity() {
    lateinit var field: TextFieldState

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AppTheme {
                val backStacks = rememberMainBackStacks()
                LaunchedEffect(Unit) { if (backStacks.visibleKey == VocabularyKey) backStacks.open(WordFormKey()) }
                MainNavigation(UserMessages(), backStacks, entryProvider = { key, _ -> entry(key) })
            }
        }
    }

    private fun entry(key: NavKey): NavEntry<NavKey> =
        if (key is WordFormKey) {
            NavEntry(key, metadata = TwoPaneSceneStrategy.detail() + BottomSheetSceneStrategy.bottomSheet()) {
                field = rememberTextFieldState()
                BasicTextField(field, Modifier.fillMaxWidth().height(700.dp))
            }
        } else {
            NavEntry(key, metadata = TwoPaneSceneStrategy.list()) { Text("$key") }
        }
}
