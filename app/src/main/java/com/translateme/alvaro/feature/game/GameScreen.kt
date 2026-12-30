package com.translateme.alvaro.feature.game

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.translateme.alvaro.R
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.domain.game.SummaryWordItem
import com.translateme.alvaro.ui.components.AnswerOptionButton
import com.translateme.alvaro.ui.components.AnswerOptionState
import com.translateme.alvaro.ui.components.AppLayout
import com.translateme.alvaro.ui.components.AppSnackbarHost
import com.translateme.alvaro.ui.components.ConfirmDialog
import com.translateme.alvaro.ui.components.DialogAction
import com.translateme.alvaro.ui.components.FullScreenLoading
import com.translateme.alvaro.ui.components.GameTopBar
import com.translateme.alvaro.ui.components.GameTopBarHeight
import com.translateme.alvaro.ui.components.LAST_SECONDS
import com.translateme.alvaro.ui.components.LightSystemBarIcons
import com.translateme.alvaro.ui.components.LivesIndicator
import com.translateme.alvaro.ui.components.LocalAppLayout
import com.translateme.alvaro.ui.components.ProvideAppLayout
import com.translateme.alvaro.ui.components.ScreenPreviews
import com.translateme.alvaro.ui.components.SecondsIndicator
import com.translateme.alvaro.ui.components.TimeBar
import com.translateme.alvaro.ui.components.TimeBarHeight
import com.translateme.alvaro.ui.components.TimeBonus
import com.translateme.alvaro.ui.components.label
import com.translateme.alvaro.ui.theme.AppTheme
import com.translateme.alvaro.ui.theme.GameTermMinHeight
import com.translateme.alvaro.ui.theme.LocalAppColors
import com.translateme.alvaro.ui.theme.LocalAppSpacing
import com.translateme.alvaro.ui.theme.game
import com.translateme.alvaro.ui.theme.gameTermAutoSize
import com.translateme.alvaro.ui.theme.gameTermStyle
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.delay
import kotlin.math.ceil

private const val LOADING_DELAY_MILLIS = 300L
private const val NEXT_QUESTION_MILLIS = 150
private const val MILLIS_PER_SECOND = 1_000f
private const val TERM_MAX_LINES = 2
private val TwoColumnsMinWidth = 600.dp
private val ColumnMaxWidth = 600.dp
private val OptionMinTouchHeight = 48.dp

@Composable
fun GameRoute(
    viewModel: GameViewModel,
    onAborted: (AbortReason) -> Unit,
    onBackClick: () -> Unit,
    snackbarHostState: SnackbarHostState,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LaunchedEffect(state) {
        (state as? GameUiState.Aborted)?.let { onAborted(it.reason) }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onEvent(GameEvent.ReturnedToForeground) }
    GameScreen(state, viewModel::onEvent, onBackClick, snackbarHostState)
}

@Composable
fun GameScreen(
    state: GameUiState,
    onEvent: (GameEvent) -> Unit,
    onBackClick: () -> Unit,
    snackbarHostState: SnackbarHostState,
) = Scaffold(
    // El resumen lo pone en otro sitio.
    snackbarHost = { if (state !is GameUiState.Finished) AppSnackbarHost(snackbarHostState) },
) { padding ->
    when (state) {
        GameUiState.Loading -> LateLoading(Modifier.padding(padding))

        is GameUiState.Playing -> PlayingContent(state, onEvent, padding)

        is GameUiState.Finished -> FinishedContent(state, onEvent, onBackClick, padding, snackbarHostState)

        // La `Route` ya está cerrando la partida.
        is GameUiState.Aborted -> Unit
    }
}

@Composable
private fun FinishedContent(
    state: GameUiState.Finished,
    onEvent: (GameEvent) -> Unit,
    onBackClick: () -> Unit,
    padding: PaddingValues,
    snackbarHostState: SnackbarHostState,
) {
    // Debajo de la barra de navegación están los botones, no la cabecera.
    LightSystemBarIcons(navigationBar = false)
    if (state.saveFailed) SaveFailedSnackbar(onRetryClick = { onEvent(GameEvent.RetrySaveClicked) }, snackbarHostState)
    GameSummaryContent(
        summary = state.summary,
        canPlayAgain = state.canPlayAgain,
        onPlayAgainClick = { onEvent(GameEvent.PlayAgainClicked) },
        onBackClick = onBackClick,
        padding = padding,
        snackbarHost = { AppSnackbarHost(snackbarHostState) },
    )
}

/** No se quita solo: mientras se vea, el progreso está sin guardar. */
@Composable
private fun SaveFailedSnackbar(
    onRetryClick: () -> Unit,
    snackbarHostState: SnackbarHostState,
) {
    val message = stringResource(R.string.summary_save_failed)
    val retry = stringResource(R.string.retry)
    val currentOnRetryClick by rememberUpdatedState(onRetryClick)
    LaunchedEffect(snackbarHostState, message, retry) {
        // Si el reintento falla tan rápido que no se llega a ver, el aviso vuelve a salir.
        while (true) {
            val result = snackbarHostState.showSnackbar(message, actionLabel = retry, duration = SnackbarDuration.Indefinite)
            if (result == SnackbarResult.ActionPerformed) currentOnRetryClick()
        }
    }
}

/** Preparar la partida suele ser inmediato: solo si tarda se ve que está cargando. */
@Composable
private fun LateLoading(modifier: Modifier) {
    var isVisible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(LOADING_DELAY_MILLIS)
        isVisible = true
    }
    if (isVisible) FullScreenLoading(modifier)
}

/** La única pantalla que mira la forma de la ventana, además de `AppLayout` (screens §2). */
@Composable
private fun PlayingContent(
    state: GameUiState.Playing,
    onEvent: (GameEvent) -> Unit,
    padding: PaddingValues,
) {
    // Debajo de la barra de navegación están las opciones, no el bloque azul.
    LightSystemBarIcons(navigationBar = false)
    BackHandler { onEvent(GameEvent.SurrenderClicked) }
    if (state.isSurrenderDialogVisible) SurrenderDialog(onEvent)
    val name = stringResource(state.status.mode.label)
    BoxWithConstraints(Modifier.fillMaxSize().semantics { paneTitle = name }) {
        if (maxWidth > maxHeight && maxWidth >= TwoColumnsMinWidth) {
            TwoColumns(state, onEvent, padding)
        } else {
            OneColumn(state, onEvent, padding, maxHeight)
        }
    }
}

/** Rendirse no va en rojo: lo respondido se guarda. */
@Composable
private fun SurrenderDialog(onEvent: (GameEvent) -> Unit) =
    ConfirmDialog(
        title = stringResource(R.string.game_surrender_title),
        actions =
            listOf(
                DialogAction(stringResource(R.string.game_keep_playing)) { onEvent(GameEvent.SurrenderDismissed) },
                DialogAction(stringResource(R.string.game_surrender)) { onEvent(GameEvent.SurrenderConfirmed) },
            ),
        onDismissRequest = { onEvent(GameEvent.SurrenderDismissed) },
    )

@Composable
private fun OneColumn(
    state: GameUiState.Playing,
    onEvent: (GameEvent) -> Unit,
    padding: PaddingValues,
    height: Dp,
) {
    val sides = padding.sides()
    val corner = CornerSize(0.dp)
    // El término siempre se ve: si no cabe todo, hacen scroll las opciones.
    val optionsMaxHeight = (height - padding.calculateTopPadding() - blockMinHeight()).coerceAtLeast(OptionMinTouchHeight)
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        GameBlock(MaterialTheme.shapes.game.copy(topStart = corner, topEnd = corner), Modifier.weight(1f).fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(top = padding.calculateTopPadding()).padding(sides).widthIn(max = ColumnMaxWidth),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Header(state, onEvent)
                Term(state, Modifier.weight(1f))
            }
        }
        Options(
            state = state,
            onEvent = onEvent,
            minOptionHeight = optionMinHeight(),
            contentPadding = PaddingValues(top = verticalMargin(), bottom = verticalMargin() + padding.calculateBottomPadding()),
            modifier = Modifier.heightIn(max = optionsMaxHeight).padding(sides).widthIn(max = ColumnMaxWidth),
        )
    }
}

@Composable
private fun TwoColumns(
    state: GameUiState.Playing,
    onEvent: (GameEvent) -> Unit,
    padding: PaddingValues,
) {
    val corner = CornerSize(0.dp)
    val bottom = padding.calculateBottomPadding()
    val margin = verticalMargin()
    val gaps = LocalAppSpacing.current.m * (state.question.options.size - 1)
    Column(Modifier.fillMaxSize()) {
        GameBlock(MaterialTheme.shapes.game.copy(corner, corner, corner, corner), Modifier.fillMaxWidth()) {
            Header(state, onEvent, Modifier.padding(top = padding.calculateTopPadding()).padding(padding.sides()))
        }
        Row(Modifier.weight(1f)) {
            GameBlock(
                shape = MaterialTheme.shapes.game.copy(topStart = corner, topEnd = corner, bottomStart = corner),
                modifier = Modifier.weight(1f).fillMaxHeight(),
            ) {
                Term(state, Modifier.padding(padding.sides(touchesEnd = false)).padding(bottom = bottom).fillMaxHeight())
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight(), Alignment.Center) {
                // Con poco alto, las opciones encogen antes que tener scroll.
                val available = (maxHeight - margin * 2 - bottom - gaps) / state.question.options.size
                Options(
                    state = state,
                    onEvent = onEvent,
                    minOptionHeight = available.coerceIn(OptionMinTouchHeight, optionMinHeight()),
                    contentPadding = PaddingValues(top = margin, bottom = margin + bottom),
                    modifier = Modifier.padding(padding.sides(touchesStart = false)),
                )
            }
        }
    }
}

@Composable
private fun GameBlock(
    shape: Shape,
    modifier: Modifier,
    content: @Composable () -> Unit,
) = Surface(modifier, shape, LocalAppColors.current.gameSurface, LocalAppColors.current.onGameSurface) {
    Box(contentAlignment = Alignment.TopCenter) { content() }
}

@Composable
private fun Header(
    state: GameUiState.Playing,
    onEvent: (GameEvent) -> Unit,
    modifier: Modifier = Modifier,
) = Column(modifier) {
    val onSurrenderClick = { onEvent(GameEvent.SurrenderClicked) }
    when (val status = state.status) {
        is GameStatusUi.Lives -> {
            GameTopBar(state.score, onSurrenderClick) { LivesIndicator(status.remaining, status.total) }
        }

        is GameStatusUi.Time -> {
            val remaining = remainingMillis(status.clock)
            val seconds by remember(remaining) { derivedStateOf { secondsOf(remaining.value) } }
            val isRunningOut = seconds <= LAST_SECONDS
            GameTopBar(
                score = state.score,
                onSurrenderClick = onSurrenderClick,
                bonus = { state.feedback?.bonusSeconds?.let { TimeBonus(it) } },
                marker = { SecondsIndicator(seconds, isRunningOut) },
            )
            val hasAnimations = hasAnimations()
            TimeBar(
                progress = {
                    val shown = if (hasAnimations) remaining.value.toFloat() else secondsOf(remaining.value) * MILLIS_PER_SECOND
                    (shown / status.barMaxMillis).coerceIn(0f, 1f)
                },
                isRunningOut = isRunningOut,
                modifier = Modifier.padding(bottom = LocalAppSpacing.current.s),
            )
        }
    }
}

/** `false` si están desactivadas en el sistema: entonces la barra avanza de segundo en segundo. */
@Composable
private fun hasAnimations(): Boolean = rememberCoroutineScope().coroutineContext[MotionDurationScale]?.scaleFactor != 0f

/** Redondea hacia arriba: solo es 0 cuando ya no queda tiempo. */
private fun secondsOf(millis: Long): Int = ceil(millis / MILLIS_PER_SECOND).toInt()

/** Se calcula en cada fotograma, a partir del instante en que se acaba. */
@Composable
private fun remainingMillis(clock: GameClock): State<Long> {
    val remaining = remember(clock) { mutableLongStateOf(clock.remainingNow()) }
    LaunchedEffect(clock) {
        while (clock is GameClock.Running) withInfiniteAnimationFrameMillis { remaining.longValue = clock.remainingNow() }
    }
    return remaining
}

private fun GameClock.remainingNow(): Long =
    when (this) {
        is GameClock.Running -> (deadlineElapsedRealtime - SystemClock.elapsedRealtime()).coerceAtLeast(0)
        is GameClock.Paused -> remainingMillis
    }

@Composable
private fun Term(
    state: GameUiState.Playing,
    modifier: Modifier = Modifier,
) = Column(
    modifier = modifier.fillMaxWidth().padding(vertical = LocalAppSpacing.current.s),
    verticalArrangement = Arrangement.spacedBy(LocalAppSpacing.current.s, Alignment.CenterVertically),
    horizontalAlignment = Alignment.CenterHorizontally,
) {
    val result = state.spokenResult()
    Text(
        text = stringResource(R.string.game_question),
        // El resultado solo se ve en los colores y los iconos: TalkBack lo dice aquí.
        modifier =
            Modifier.semantics {
                liveRegion = LiveRegionMode.Polite
                if (result != null) contentDescription = result
            },
        color = LocalAppColors.current.onGameSurfaceVariant,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyLarge,
    )
    AnimatedQuestion(state) { (question) ->
        val typography = MaterialTheme.typography
        val style = if (LocalAppLayout.current.isTablet) typography.displayLarge else typography.displayMedium
        Text(
            text = AnnotatedString(question.term, SpanStyle(localeList = LocaleList(question.languageCode))),
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis,
            maxLines = TERM_MAX_LINES,
            autoSize = gameTermAutoSize(style),
            style = gameTermStyle(style, question.languageCode),
        )
    }
}

@Composable
private fun GameUiState.Playing.spokenResult(): String? =
    when {
        feedback == null -> null
        feedback.selectedIndex == feedback.correctIndex -> stringResource(R.string.game_correct)
        else -> stringResource(R.string.game_incorrect, question.options[feedback.correctIndex])
    }

@Composable
private fun Options(
    state: GameUiState.Playing,
    onEvent: (GameEvent) -> Unit,
    minOptionHeight: Dp,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) = AnimatedQuestion(state, modifier) { shown ->
    EqualHeightColumn(
        minItemHeight = minOptionHeight,
        spacing = LocalAppSpacing.current.m,
        modifier = Modifier.verticalScroll(rememberScrollState()).padding(contentPadding),
    ) {
        shown.question.options.forEachIndexed { index, option ->
            AnswerOptionButton(option, shown.optionState(index), { onEvent(GameEvent.OptionSelected(shown.question.number, index)) })
        }
    }
}

private fun GameUiState.Playing.optionState(index: Int): AnswerOptionState =
    when {
        feedback == null -> AnswerOptionState.AVAILABLE
        index == feedback.correctIndex -> AnswerOptionState.CORRECT
        index == feedback.selectedIndex -> AnswerOptionState.INCORRECT
        else -> AnswerOptionState.LOCKED
    }

/** Funde una pregunta con la siguiente. La que se va conserva su último estado. */
@Composable
private fun AnimatedQuestion(
    state: GameUiState.Playing,
    modifier: Modifier = Modifier,
    content: @Composable (GameUiState.Playing) -> Unit,
) = AnimatedContent(
    targetState = state,
    modifier = modifier,
    transitionSpec = { fadeIn(tween(NEXT_QUESTION_MILLIS)) togetherWith fadeOut(tween(NEXT_QUESTION_MILLIS)) using null },
    contentAlignment = Alignment.Center,
    contentKey = { it.question.number },
) { content(it) }

/** Todos los elementos miden lo que el más alto. */
@Composable
private fun EqualHeightColumn(
    minItemHeight: Dp,
    spacing: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) = Layout(content, modifier) { measurables, constraints ->
    val width = constraints.maxWidth
    val height = measurables.maxOf { it.minIntrinsicHeight(width) }.coerceAtLeast(minItemHeight.roundToPx())
    val gap = spacing.roundToPx()
    val items = measurables.map { it.measure(Constraints.fixed(width, height)) }
    layout(width, height * items.size + gap * (items.size - 1)) {
        items.forEachIndexed { index, item -> item.place(0, index * (height + gap)) }
    }
}

/** Con el contenido más pequeño posible: la cabecera, "¿Qué significa?" y el término en dos líneas. */
@Composable
private fun blockMinHeight(): Dp {
    val typography = MaterialTheme.typography
    val spacing = LocalAppSpacing.current
    return with(LocalDensity.current) {
        val header = max(GameTopBarHeight, typography.headlineSmall.lineHeight.toDp()) + TimeBarHeight
        header + typography.bodyLarge.lineHeight.toDp() + GameTermMinHeight.toDp() + spacing.s * 4
    }
}

private val AppLayout.isTablet get() = this == AppLayout.MEDIUM || this == AppLayout.EXPANDED

@Composable
private fun optionMinHeight(): Dp =
    when (LocalAppLayout.current) {
        AppLayout.COMPACT -> 68.dp
        AppLayout.SHORT -> 64.dp
        AppLayout.MEDIUM, AppLayout.EXPANDED -> 80.dp
    }

@Composable
private fun verticalMargin(): Dp =
    LocalAppSpacing.current.run {
        when (LocalAppLayout.current) {
            AppLayout.COMPACT -> l
            AppLayout.SHORT -> s
            AppLayout.MEDIUM, AppLayout.EXPANDED -> xl
        }
    }

/** El margen de la pantalla más los insets de los lados que toca. */
@Composable
internal fun PaddingValues.sides(
    touchesStart: Boolean = true,
    touchesEnd: Boolean = true,
): PaddingValues {
    val margin = LocalAppSpacing.current.run { if (LocalAppLayout.current == AppLayout.COMPACT) l else xl }
    val direction = LocalLayoutDirection.current
    return PaddingValues(
        start = margin + if (touchesStart) calculateStartPadding(direction) else 0.dp,
        end = margin + if (touchesEnd) calculateEndPadding(direction) else 0.dp,
    )
}

private val GameStatusUi.mode: GameMode
    get() =
        when (this) {
            is GameStatusUi.Lives -> GameMode.SURVIVAL
            is GameStatusUi.Time -> GameMode.TIME_ATTACK
        }

@ScreenPreviews
@Composable
private fun SurvivalGameScreenPreview() = Preview(GameStatusUi.Lives(remaining = 3, total = 3), feedback = null)

@ScreenPreviews
@Composable
private fun TimeAttackGameScreenPreview() =
    Preview(
        status = GameStatusUi.Time(GameClock.Paused(remainingMillis = 9_000), barMaxMillis = 15_000),
        feedback = FeedbackUi(correctIndex = 1, selectedIndex = 3),
    )

@ScreenPreviews
@Composable
private fun LastSecondsGameScreenPreview() =
    Preview(
        status = GameStatusUi.Time(GameClock.Paused(remainingMillis = 4_000), barMaxMillis = 15_000),
        feedback = FeedbackUi(correctIndex = 1, selectedIndex = 1, bonusSeconds = 3),
    )

@ScreenPreviews
@Composable
private fun SurrenderGameScreenPreview() =
    Preview(GameStatusUi.Lives(remaining = 2, total = 3), feedback = null, isSurrenderDialogVisible = true)

@ScreenPreviews
@Composable
private fun SummaryGameScreenPreview() =
    Preview(GameUiState.Finished(previewSummary(isVocabularyCompleted = true), canPlayAgain = true, saveFailed = false))

@ScreenPreviews
@Composable
private fun SaveFailedSummaryGameScreenPreview() =
    Preview(GameUiState.Finished(previewSummary(isVocabularyCompleted = false), canPlayAgain = false, saveFailed = true))

private fun previewSummary(isVocabularyCompleted: Boolean): GameSummaryUi {
    val item = { term: String, translation: String, isCorrect: Boolean ->
        SummaryWordItem(term, translation, "de", isCorrect, ownerId = "yo", isInMyVocabulary = true)
    }
    return GameSummaryUi(
        mode = GameMode.SURVIVAL,
        correct =
            persistentListOf(
                item("Brücke", "puente", true),
                item("Ecke", "esquina", true),
                item("Reise", "viaje", true),
                item("übersetzen", "traducir", true),
                item("doch", "sí", true),
            ),
        failed = persistentListOf(item("Umweg", "rodeo", false), item("Geschwindigkeitsgrenze", "límite de velocidad", false)),
        isVocabularyCompleted = isVocabularyCompleted,
    )
}

@Composable
private fun Preview(
    status: GameStatusUi,
    feedback: FeedbackUi?,
    isSurrenderDialogVisible: Boolean = false,
) = Preview(
    GameUiState.Playing(
        question = QuestionUi(number = 5, "Umweg", "de", persistentListOf("puente", "rodeo", "esquina", "viaje")),
        status = status,
        score = 4,
        feedback = feedback,
        isSurrenderDialogVisible = isSurrenderDialogVisible,
    ),
)

@Composable
private fun Preview(state: GameUiState) =
    AppTheme {
        ProvideAppLayout {
            GameScreen(state, onEvent = {}, onBackClick = {}, snackbarHostState = remember { SnackbarHostState() })
        }
    }
