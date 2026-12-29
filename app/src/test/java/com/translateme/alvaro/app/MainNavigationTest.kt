package com.translateme.alvaro.app

import android.os.Bundle
import android.os.Looper
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.ui.navigation.VocabularyKey
import com.translateme.alvaro.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

private const val COMPACT = "en-w599dp-h900dp-mdpi"
private const val MEDIUM = "en-w600dp-h900dp-mdpi"
private const val SHORT = "en-w800dp-h360dp-land-mdpi"
private const val EXPANDED = "en-w1280dp-h800dp-land-mdpi"

/** La navegación montada de verdad, con pantallas de prueba. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = COMPACT)
class MainNavigationTest {
    private val controller = Robolectric.buildActivity(TestActivity::class.java).setup()
    private val activity get() = controller.get()

    @Test
    fun `la app abre en Vocabulario`() {
        settle()

        assertNotNull(node("screen VocabularyKey"))
        assertTrue(isSelected("Vocabulary"))
    }

    @Test
    fun `con menos de 600 dp la navegacion es una barra inferior`() = assertBottomBar()

    @Test
    @Config(qualifiers = MEDIUM)
    fun `con 600 dp la navegacion es un rail`() = assertRail()

    @Test
    @Config(qualifiers = SHORT)
    fun `en un movil en horizontal la navegacion es un rail`() = assertRail()

    @Test
    @Config(qualifiers = EXPANDED)
    fun `en una tablet en horizontal la navegacion es un rail`() = assertRail()

    @Test
    @Config(qualifiers = SHORT)
    fun `en un movil en horizontal los destinos se reparten por todo el alto`() = assertSpreadRail()

    @Test
    @Config(qualifiers = EXPANDED)
    fun `en una tablet en horizontal los destinos se reparten por todo el alto`() = assertSpreadRail()

    @Test
    @Config(qualifiers = SHORT, fontScale = 2f)
    fun `en un movil en horizontal con la fuente al 200 los destinos caben sin pisarse`() {
        settle()
        val gaps = verticalGaps()

        assertTrue("Huecos: $gaps", gaps.all { it >= 0 })
        assertTouchTargets(itemBounds())
    }

    @Test
    @Config(qualifiers = MEDIUM)
    fun `en una tablet en vertical los destinos van juntos y centrados`() = assertCenteredRail()

    @Test
    fun `atras vuelve a Vocabulario y despues sale de la app`() {
        listOf("Home", "Practice", "Profile").forEach { destination ->
            tap(destination)
            assertTrue(isSelected(destination))

            back()

            assertNotNull(node("screen VocabularyKey"))
            assertTrue(isSelected("Vocabulary"))
            assertFalse(activity.isFinishing)
        }

        back()

        assertTrue(activity.isFinishing)
    }

    @Test
    fun `la lista de Vocabulario conserva su posicion al cambiar de destino y volver`() {
        settle()
        activity.listState.requestScrollToItem(40)
        settle()

        tap("Practice")
        assertNull(node("row 40"))
        tap("Vocabulary")

        assertEquals(40, activity.listState.firstVisibleItemIndex)
        assertNotNull(node("row 40"))
    }

    @Test
    fun `el destino y la posicion de la lista sobreviven a recrear la pantalla`() {
        settle()
        activity.listState.requestScrollToItem(40)
        settle()
        tap("Practice")

        controller.recreate()
        settle()

        assertTrue(isSelected("Practice"))
        tap("Vocabulary")
        assertEquals(40, activity.listState.firstVisibleItemIndex)
    }

    @Test
    fun `la navegacion no se ve en las pantallas secundarias y vuelve al salir`() {
        settle()
        listOf(GameKey(GameMode.SURVIVAL), SettingsKey, LanguagePickerKey(isFirstTime = false)).forEach { key ->
            activity.backStacks.open(key)
            settle()
            assertNotNull(node("screen $key"))
            assertNull(node("Vocabulary"))

            back()

            assertNotNull(node("Vocabulary"))
        }
    }

    @Test
    fun `un aviso se ve en la pantalla visible y se confirma al cerrarse`() {
        settle()
        activity.messages.send(UserMessage.GameInterrupted)
        settle()

        assertNotNull(node("The game was interrupted and wasn't saved"))
        assertEquals(1, activity.messages.pending.value.size)

        activity.snackbarHostState.currentSnackbarData!!.dismiss()
        settle()

        assertNull(node("The game was interrupted and wasn't saved"))
        assertEquals(0, activity.messages.pending.value.size)
    }

    @Test
    fun `un error inesperado se cuenta con su aviso`() {
        settle()
        activity.messages.send(UserMessage.UnexpectedError)
        settle()

        assertNotNull(node("Something went wrong. Try again."))
    }

    private fun assertBottomBar() {
        settle()
        val items = itemBounds()
        assertEquals("Una sola fila", 1, items.map { it.top }.distinct().size)
        assertTrue("Abajo", items.all { it.top > rootSize().height / 2 })
        assertTouchTargets(items)
    }

    private fun assertRail() {
        settle()
        val items = itemBounds()
        assertEquals("Una sola columna", 1, items.map { it.left }.distinct().size)
        assertTrue("A la izquierda", items.all { it.right < rootSize().width / 4 })
        assertTrue("Dentro de la ventana", items.all { it.bottom <= rootSize().height })
        assertTouchTargets(items)
    }

    private fun assertSpreadRail() {
        settle()
        val gaps = verticalGaps()

        // Los bordes llevan además los 4 dp de margen del rail de Material.
        assertTrue("Los huecos son casi iguales: $gaps", gaps.max() - gaps.min() <= 5)
        assertEquals("Mismo hueco arriba que abajo: $gaps", gaps.first(), gaps.last(), 2f)
    }

    private fun assertCenteredRail() {
        settle()
        val gaps = verticalGaps()

        assertEquals("Mismo hueco arriba que abajo: $gaps", gaps.first(), gaps.last(), 2f)
        assertTrue("Juntos: $gaps", gaps.drop(1).dropLast(1).all { it < 24 })
    }

    /** Lo que queda libre encima del primer destino, entre ellos y debajo del último. */
    private fun verticalGaps(): List<Float> {
        val items = itemBounds()
        val edges = listOf(0f) + items.flatMap { listOf(it.top, it.bottom) } + rootSize().height.toFloat()
        return edges.chunked(2) { (start, end) -> end - start }
    }

    /** Las ventanas de prueba son `mdpi`: un píxel es un dp. */
    private fun assertTouchTargets(items: List<Rect>) = assertTrue("48 dp", items.all { it.width >= 48 && it.height >= 48 })

    private fun itemBounds() =
        listOf("Home", "Vocabulary", "Practice", "Profile").map { checkNotNull(node(it)) { "Falta $it" }.boundsInRoot }

    private fun isSelected(label: String) = node(label)?.config?.getOrNull(SemanticsProperties.Selected) == true

    private fun tap(label: String) {
        settle()
        checkNotNull(node(label)) { "Falta $label" }.config[SemanticsActions.OnClick].action!!.invoke()
        settle()
    }

    private fun back() {
        activity.onBackPressedDispatcher.onBackPressed()
        settle()
    }

    /** Deja terminar la composición y las animaciones. */
    private fun settle() = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2))

    private fun node(text: String): SemanticsNode? =
        root().semanticsOwner.getAllSemanticsNodes(mergingEnabled = true).find { node ->
            node.config
                .getOrNull(SemanticsProperties.Text)
                .orEmpty()
                .any { it.text == text }
        }

    private fun rootSize() = root().semanticsOwner.rootSemanticsNode.size

    private fun root(): RootForTest {
        val composeView = activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup
        return composeView.getChildAt(0) as RootForTest
    }
}

class TestActivity : ComponentActivity() {
    val messages = UserMessages()
    lateinit var backStacks: MainBackStacks
    lateinit var listState: LazyListState
    lateinit var snackbarHostState: SnackbarHostState

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            AppTheme {
                backStacks = rememberMainBackStacks()
                MainNavigation(messages, backStacks, entryProvider = ::testEntry)
            }
        }
    }

    private fun testEntry(
        key: NavKey,
        snackbarHostState: SnackbarHostState,
    ) = NavEntry(key) {
        this.snackbarHostState = snackbarHostState
        Text("screen $key")
        if (key == VocabularyKey) {
            listState = rememberLazyListState()
            LazyColumn(Modifier.fillMaxSize(), listState) {
                items(100) { Text("row $it") }
            }
        }
        SnackbarHost(snackbarHostState)
    }
}
