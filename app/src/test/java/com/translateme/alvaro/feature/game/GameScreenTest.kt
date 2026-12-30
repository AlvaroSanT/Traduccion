package com.translateme.alvaro.feature.game

import android.os.SystemClock
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import androidx.test.espresso.Espresso
import com.translateme.alvaro.ui.components.ProvideAppLayout
import com.translateme.alvaro.ui.theme.AppTheme
import com.translateme.alvaro.ui.theme.LightAppColors
import com.translateme.alvaro.ui.theme.LightColors
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

private const val TERM = "Umweg"
private const val CORRECT = 1
private const val WRONG = 3
private const val LIFE_LOST_MILLIS = 300L
private const val BONUS_MILLIS = 300L

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-rES-w411dp-h891dp-hdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class GameScreenTest {
    /** La escala de las animaciones en los ajustes del sistema. */
    private val motionScale =
        object : MotionDurationScale {
            override var scaleFactor by mutableStateOf(1f)
        }

    @get:Rule
    val compose = createComposeRule(effectContext = motionScale)

    private val options = persistentListOf("puente", "rodeo", "esquina", "viaje")
    private val events = mutableListOf<GameEvent>()
    private lateinit var backDispatcher: OnBackPressedDispatcher
    private var state by mutableStateOf<GameUiState>(playing())

    @Test
    fun `se ven el termino, las 4 opciones, la bandera, las vidas y los aciertos`() {
        show(playing(status = GameStatusUi.Lives(remaining = 2, total = 3), score = 4))

        compose.onNodeWithText("¿Qué significa?").assertIsDisplayed()
        compose.onNodeWithText(TERM).assertIsDisplayed()
        options.forEach { compose.onNodeWithText(it).assertIsDisplayed().assertIsEnabled() }
        compose
            .onNodeWithContentDescription("Rendirse")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        compose.onNodeWithContentDescription("2 de 3 vidas").assertIsDisplayed()
        compose.onNodeWithContentDescription("4 aciertos").assertIsDisplayed()
    }

    @Test
    fun `las vidas que quedan son corazones blancos`() {
        show(playing())

        repeat(3) { heart -> assertTrue("Corazón $heart", heartPixels(heart).any { it == LightAppColors.onGameSurface }) }
        repeat(3) { heart -> assertTrue("Corazón $heart", heartPixels(heart).none { it == LightAppColors.gameAccent }) }
    }

    @Test
    fun `al perder una vida, su corazon crece y se desvanece en 300 ms sin dejar contorno`() {
        show(playing())
        val whole = paintedWidth(heart = 2)
        compose.mainClock.autoAdvance = false

        loseLife()
        compose.mainClock.advanceTimeBy(LIFE_LOST_MILLIS / 2)

        val halfway = paintedWidth(heart = 2)
        assertTrue("De $whole a $halfway", halfway > whole)
        assertTrue("Sigue opaco", heartPixels(heart = 2).none { it == LightAppColors.onGameSurface })
        assertEquals(listOf(whole, whole), listOf(paintedWidth(heart = 0), paintedWidth(heart = 1)))

        // El fotograma de más es el que tarda en empezar.
        compose.mainClock.advanceTimeBy(LIFE_LOST_MILLIS / 2 + 32)

        assertLost(heart = 2)
        compose.onNodeWithContentDescription("2 de 3 vidas").assertIsDisplayed()
    }

    @Test
    fun `con las animaciones desactivadas la vida se pierde sin animacion`() {
        motionScale.scaleFactor = 0f
        show(playing())
        compose.mainClock.autoAdvance = false

        loseLife()

        assertLost(heart = 2)
    }

    @Test
    fun `una vida que ya estaba perdida no se vuelve a animar al recrear la pantalla`() {
        compose.mainClock.autoAdvance = false

        show(playing(status = GameStatusUi.Lives(remaining = 2, total = 3)))
        compose.mainClock.advanceTimeByFrame()

        assertLost(heart = 2)
    }

    @Test
    fun `en Contrarreloj el marcador son los segundos, hacia arriba, y la barra`() {
        show(playing(status = GameStatusUi.Time(GameClock.Paused(7_400), barMaxMillis = 15_000)))

        compose.onNodeWithText("8 s").assertIsDisplayed()
        compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo(7_400f / 15_000, 0f..1f))).assertIsDisplayed()
        compose.onNodeWithContentDescription("vidas", substring = true).assertDoesNotExist()
    }

    @Test
    fun `por encima de 15 s la barra sigue llena`() {
        show(playing(status = GameStatusUi.Time(GameClock.Paused(18_000), barMaxMillis = 15_000)))

        compose.onNodeWithText("18 s").assertIsDisplayed()
        compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo(1f, 0f..1f))).assertIsDisplayed()
    }

    @Test
    fun `con las animaciones desactivadas la barra avanza de segundo en segundo`() {
        motionScale.scaleFactor = 0f
        show(playing(status = GameStatusUi.Time(GameClock.Paused(7_400), barMaxMillis = 15_000)))

        compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo(8_000f / 15_000, 0f..1f))).assertIsDisplayed()
    }

    @Test
    fun `una partida nueva empieza con 15 s y la barra se vacia con el tiempo`() {
        compose.mainClock.autoAdvance = false
        val deadline = SystemClock.elapsedRealtime() + 15_000

        // Dibujar también adelanta el reloj, más o menos según la máquina: la barra está entre lo de antes y lo de después.
        fun left() = (deadline - SystemClock.elapsedRealtime()) / 15_000f

        fun assertProgressSince(before: Float) {
            val shown = progress()
            assertTrue("$shown no está entre ${left()} y $before", shown in left()..before)
        }

        val atStart = left()
        show(playing(status = GameStatusUi.Time(GameClock.Running(deadline), barMaxMillis = 15_000)))
        assertProgressSince(atStart)
        compose.onNodeWithText("15 s").assertIsDisplayed()

        ShadowSystemClock.advanceBy(Duration.ofSeconds(6))
        val afterSixSeconds = left()
        repeat(2) { compose.mainClock.advanceTimeByFrame() }
        assertProgressSince(afterSixSeconds)
        compose.onNodeWithText("9 s").assertIsDisplayed()
    }

    @Test
    fun `con mas de 5 s la barra es blanca y los segundos no llevan pildora`() {
        show(playing(status = time(5_001)))

        assertTrue(LightAppColors.gameAccent !in pixels(compose.onNodeWithText("6 s")))
        assertTrue(LightAppColors.gameAccent !in pixels(compose.onNode(isTimeBar)))
        assertTrue(LightAppColors.onGameSurface in pixels(compose.onNode(isTimeBar)))
        compose.onNodeWithContentDescription("Últimos 5 segundos").assertDoesNotExist()
    }

    @Test
    fun `con 5 s la barra cambia de color y los segundos van en una pildora`() {
        show(playing(status = time(5_000)))

        val seconds = pixels(compose.onNodeWithText("5 s"))
        assertTrue(LightAppColors.gameAccent in seconds)
        assertTrue(LightAppColors.onGameAccent in seconds)
        assertTrue(LightAppColors.gameAccent in pixels(compose.onNode(isTimeBar)))
        assertTrue(LightAppColors.onGameSurface !in pixels(compose.onNode(isTimeBar)))
    }

    @Test
    fun `al quedar 5 s se avisa, y el aviso no cambia con cada segundo`() {
        show(playing(status = time(5_000)))
        assertAnnounced("Últimos 5 segundos")

        state = playing(status = time(2_000))

        compose.onNodeWithText("2 s").assertIsDisplayed()
        assertAnnounced("Últimos 5 segundos")
    }

    @Test
    fun `un acierto que suma tiempo muestra +3 s junto a los segundos hasta la siguiente pregunta`() {
        show(playing(status = time(7_000), feedback = FeedbackUi(CORRECT, CORRECT, bonusSeconds = 3)))

        compose.onNodeWithText("7 s").assertIsDisplayed()
        compose.onNodeWithText("+3 s").assertIsDisplayed()

        state = playing(number = 2, status = time(7_000))

        compose.onNodeWithText("+3 s").assertDoesNotExist()
    }

    @Test
    fun `un fallo no muestra tiempo sumado`() {
        show(playing(status = time(7_000), feedback = FeedbackUi(CORRECT, WRONG)))

        compose.onNodeWithText("+", substring = true).assertDoesNotExist()
    }

    @Test
    fun `+3 s sube 8 dp en 300 ms`() {
        show(playing(status = time(4_000)))
        compose.mainClock.autoAdvance = false

        Snapshot.withMutableSnapshot { state = playing(status = time(7_000), feedback = FeedbackUi(CORRECT, CORRECT, bonusSeconds = 3)) }
        repeat(2) { compose.mainClock.advanceTimeByFrame() }
        val start = bounds("+3 s").top
        compose.mainClock.advanceTimeBy(BONUS_MILLIS + 32)

        assertEquals(8f, (start - bounds("+3 s").top).value, 0.5f)
    }

    @Test
    @Config(qualifiers = "es-rES-w360dp-h640dp-hdpi", fontScale = 2f)
    fun `con la fuente al 200 +3 s cabe entre la bandera y los segundos`() {
        show(playing(status = time(18_000), score = 12, feedback = FeedbackUi(CORRECT, CORRECT, bonusSeconds = 3)))

        val flag = compose.onNodeWithContentDescription("Rendirse").getUnclippedBoundsInRoot()
        assertTrue("${bounds("+3 s")} pisa $flag", flag.right <= bounds("+3 s").left)
        assertTrue("${bounds("+3 s")} pisa ${bounds("18 s")}", bounds("+3 s").right <= bounds("18 s").left)
    }

    @Test
    fun `tocar una opcion responde a la pregunta que se ve`() {
        show(playing(number = 7))

        compose.onNodeWithText("esquina").performClick()

        assertEquals(listOf(GameEvent.OptionSelected(questionNumber = 7, index = 2)), events)
    }

    @Test
    fun `tocar la bandera pide rendirse`() {
        show(playing())

        compose.onNodeWithContentDescription("Rendirse").performClick()

        assertEquals(listOf(GameEvent.SurrenderClicked), events)
    }

    @Test
    fun `atras pide rendirse, tambien con el resultado en pantalla`() {
        show(playing())
        pressBack()

        state = playing(feedback = FeedbackUi(correctIndex = CORRECT, selectedIndex = CORRECT))
        pressBack()

        assertEquals(listOf(GameEvent.SurrenderClicked, GameEvent.SurrenderClicked), events)
    }

    @Test
    fun `el dialogo pregunta si te rindes, con Seguir jugando arriba y Rendirse debajo`() {
        show(playing().copy(isSurrenderDialogVisible = true))

        compose.onNodeWithText("¿Te rindes?").assertIsDisplayed()
        listOf("Seguir jugando", "Rendirse").forEach { compose.onNodeWithText(it).assertIsDisplayed().assertHeightIsAtLeast(48.dp) }
        assertTrue(bounds("Seguir jugando").bottom <= bounds("Rendirse").top)

        compose.onNodeWithText("Seguir jugando").performClick()
        compose.onNodeWithText("Rendirse").performClick()

        assertEquals(listOf(GameEvent.SurrenderDismissed, GameEvent.SurrenderConfirmed), events)
    }

    @Test
    fun `atras con el dialogo abierto lo cierra y sigue la partida`() {
        show(playing().copy(isSurrenderDialogVisible = true))

        Espresso.pressBack()

        assertEquals(listOf(GameEvent.SurrenderDismissed), events)
    }

    @Test
    fun `sin haberlo pedido no hay dialogo`() {
        show(playing())

        compose.onNodeWithText("¿Te rindes?").assertDoesNotExist()
    }

    @Test
    fun `con un acierto, la opcion sale en verde con un icono y las demas bloqueadas`() {
        show(playing(feedback = FeedbackUi(correctIndex = CORRECT, selectedIndex = CORRECT)))

        assertMarked(CORRECT, LightAppColors.successContainer, LightAppColors.onSuccessContainer)
        listOf(0, 2, 3).forEach { assertPlain(it) }
        assertAnnounced("Correcto")
    }

    @Test
    fun `con un fallo, la elegida sale en rojo y la correcta en verde, cada una con su icono`() {
        show(playing(feedback = FeedbackUi(correctIndex = CORRECT, selectedIndex = WRONG)))

        assertMarked(CORRECT, LightAppColors.successContainer, LightAppColors.onSuccessContainer)
        assertMarked(WRONG, LightColors.errorContainer, LightColors.onErrorContainer)
        listOf(0, 2).forEach { assertPlain(it) }
        assertAnnounced("Incorrecto. La respuesta es rodeo")
    }

    @Test
    fun `sin tiempo solo se marca la correcta`() {
        show(playing(feedback = FeedbackUi(correctIndex = CORRECT, selectedIndex = null)))

        assertMarked(CORRECT, LightAppColors.successContainer, LightAppColors.onSuccessContainer)
        listOf(0, 2, 3).forEach { assertPlain(it) }
        assertAnnounced("Incorrecto. La respuesta es rodeo")
    }

    @Test
    fun `con el resultado en pantalla, tocar otra opcion no hace nada`() {
        show(playing(feedback = FeedbackUi(correctIndex = CORRECT, selectedIndex = WRONG)))

        options.forEach { compose.onNodeWithText(it).assertIsNotEnabled().performClick() }

        assertEquals(emptyList<GameEvent>(), events)
    }

    @Test
    fun `la siguiente pregunta sustituye a la anterior y se puede responder`() {
        show(playing(feedback = FeedbackUi(correctIndex = CORRECT, selectedIndex = CORRECT)))

        state = playing(number = 2, term = "Brücke")
        compose.waitForIdle()

        compose.onNodeWithText(TERM).assertDoesNotExist()
        compose.onNodeWithText("Brücke").assertIsDisplayed()
        compose.onNodeWithText("puente").assertIsEnabled().performClick()
        assertEquals(listOf(GameEvent.OptionSelected(questionNumber = 2, index = 0)), events)
    }

    @Test
    fun `en vertical el termino esta arriba y las opciones debajo`() {
        show(playing())

        assertOneColumn()
        optionBounds().forEach { assertTrue("Alto: ${it.height}", it.height >= 68.dp) }
    }

    @Test
    @Config(qualifiers = "es-rES-w800dp-h1280dp-hdpi")
    fun `en una tablet en vertical hay una columna de 600 dp como maximo`() {
        show(playing())

        assertOneColumn()
        optionBounds().forEach {
            assertTrue("Ancho: ${it.width}", it.width <= 600.dp)
            assertTrue("Alto: ${it.height}", it.height >= 80.dp)
        }
    }

    @Test
    @Config(qualifiers = "es-rES-w599dp-h400dp-land-hdpi")
    fun `apaisada con menos de 600 dp de ancho hay una columna`() {
        show(playing())

        assertTrue(bounds(TERM).bottom <= optionBounds().first().top)
    }

    @Test
    @Config(qualifiers = "es-rES-w891dp-h411dp-land-hdpi")
    fun `en un movil apaisado hay dos columnas sin scroll`() {
        show(playing())

        assertTwoColumns()
        optionBounds().forEach { assertTrue("Alto: ${it.height}", it.height >= 63.9.dp) }
    }

    @Test
    @Config(qualifiers = "es-rES-w600dp-h320dp-land-hdpi")
    fun `en el movil apaisado mas pequeño tambien caben sin scroll`() {
        show(playing(status = GameStatusUi.Time(GameClock.Paused(15_000), barMaxMillis = 15_000)))

        assertTwoColumns()
        optionBounds().forEach { assertTrue("Alto: ${it.height}", it.height >= 48.dp) }
    }

    @Test
    @Config(qualifiers = "es-rES-w1280dp-h800dp-land-hdpi")
    fun `en una tablet apaisada hay dos columnas sin scroll`() {
        show(playing())

        assertTwoColumns()
    }

    @Test
    fun `las cuatro opciones miden lo mismo aunque una ocupe dos lineas`() {
        show(playing(options = persistentListOf("sí", "dar un rodeo muy largo y lento", "no", "ya")))

        assertEquals(1, optionBounds(listOf("sí", "dar un rodeo muy largo y lento", "no", "ya")).map { it.height }.distinct().size)
    }

    @Test
    @Config(qualifiers = "es-rES-w360dp-h640dp-hdpi", fontScale = 2f)
    fun `con la fuente al 200 se ve el termino y se llega a todas las opciones`() {
        show(playing())

        options.forEach { compose.onNodeWithText(it).performScrollTo().assertIsDisplayed() }
        compose.onNodeWithText(TERM).assertIsDisplayed()
    }

    private fun assertMarked(
        index: Int,
        container: Color,
        content: Color,
    ) {
        val (background, hasIcon) = look(index, content)
        assertEquals(options[index], container, background)
        assertTrue("Sin icono: ${options[index]}", hasIcon)
    }

    private fun assertPlain(index: Int) {
        val (background, hasIcon) = look(index, LightColors.onSurfaceVariant)
        assertEquals(options[index], LightColors.surfaceContainer, background)
        assertTrue("Con icono: ${options[index]}", !hasIcon)
    }

    /** El color del fondo y si hay algo pintado con [content] donde va el icono, a la izquierda del texto. */
    private fun look(
        index: Int,
        content: Color,
    ): Pair<Color, Boolean> {
        val pixels = compose.onNodeWithText(options[index]).captureToImage().toPixelMap()
        val iconArea = (0 until pixels.width / 6).flatMap { x -> (0 until pixels.height).map { y -> pixels[x, y] } }
        return pixels[pixels.width / 2, pixels.height / 8] to (content in iconArea)
    }

    /** Falla la pregunta que se ve y deja pasar los fotogramas en los que se entera la pantalla. */
    private fun loseLife() {
        // Con el reloj parado, el cambio no llega a la pantalla si no se avisa.
        Snapshot.withMutableSnapshot {
            state =
                playing(
                    status = GameStatusUi.Lives(remaining = 2, total = 3),
                    feedback = FeedbackUi(correctIndex = CORRECT, selectedIndex = WRONG),
                )
        }
        repeat(2) { compose.mainClock.advanceTimeByFrame() }
    }

    /** Donde estaba el corazón no queda nada, tampoco el contorno. */
    private fun assertLost(heart: Int) = assertEquals("Queda algo pintado", 0, paintedWidth(heart))

    /** Cuántas columnas de píxeles del hueco del corazón tienen algo que no es el fondo. */
    private fun paintedWidth(heart: Int): Int = heartColumns(heart).count { column -> column.any { it != LightAppColors.gameSurface } }

    private fun heartPixels(heart: Int): List<Color> = heartColumns(heart).flatten()

    private fun heartColumns(heart: Int): List<List<Color>> {
        val pixels = compose.onNodeWithContentDescription("de 3 vidas", substring = true).captureToImage().toPixelMap()
        val width = pixels.width / 3
        return (heart * width until (heart + 1) * width).map { x -> (0 until pixels.height).map { y -> pixels[x, y] } }
    }

    private val isTimeBar = SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo)

    private fun progress(): Float =
        compose
            .onNode(isTimeBar)
            .fetchSemanticsNode()
            .config[SemanticsProperties.ProgressBarRangeInfo]
            .current

    private fun time(remainingMillis: Long) = GameStatusUi.Time(GameClock.Paused(remainingMillis), barMaxMillis = 15_000)

    private fun pixels(node: SemanticsNodeInteraction): Set<Color> {
        val pixels = node.captureToImage().toPixelMap()
        return (0 until pixels.width).flatMapTo(mutableSetOf()) { x -> (0 until pixels.height).map { y -> pixels[x, y] } }
    }

    private fun assertAnnounced(result: String) =
        compose
            .onNodeWithContentDescription(result)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))

    private fun assertOneColumn() {
        val options = optionBounds()
        assertTrue(bounds(TERM).bottom <= options.first().top)
        assertEquals(1, options.map { it.left }.distinct().size)
        assertNoScroll()
    }

    private fun assertTwoColumns() {
        val options = optionBounds()
        assertTrue(options.all { bounds(TERM).right <= it.left })
        assertEquals(1, options.map { it.left }.distinct().size)
        assertNoScroll()
    }

    private fun assertNoScroll() {
        val root = compose.onRoot().getUnclippedBoundsInRoot()
        optionBounds().forEach { assertTrue("Se sale: $it", it.top >= root.top && it.bottom <= root.bottom) }
        val canScroll =
            SemanticsMatcher("tiene scroll") { node ->
                node.config.getOrElseNullable(SemanticsProperties.VerticalScrollAxisRange) { null }?.let { it.maxValue() > 0f } == true
            }
        compose.onNode(canScroll).assertDoesNotExist()
    }

    private fun optionBounds(texts: List<String> = options): List<DpRect> = texts.map(::bounds)

    private fun bounds(text: String): DpRect = compose.onNode(hasText(text)).getUnclippedBoundsInRoot()

    private fun playing(
        number: Int = 1,
        term: String = TERM,
        options: ImmutableList<String> = persistentListOf("puente", "rodeo", "esquina", "viaje"),
        status: GameStatusUi = GameStatusUi.Lives(remaining = 3, total = 3),
        score: Int = 0,
        feedback: FeedbackUi? = null,
    ) = GameUiState.Playing(QuestionUi(number, term, "de", options), status, score, feedback)

    private fun pressBack() {
        compose.runOnIdle { backDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private fun show(initial: GameUiState) {
        state = initial
        compose.setContent {
            backDispatcher = checkNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
            AppTheme { ProvideAppLayout { GameScreen(state, { events += it }, onBackClick = {}, SnackbarHostState()) } }
        }
    }
}
