package com.translateme.alvaro.feature.game

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.R
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.domain.game.SummaryWordItem
import com.translateme.alvaro.ui.components.AppLayout
import com.translateme.alvaro.ui.components.LocalAppLayout
import com.translateme.alvaro.ui.components.PrimaryButton
import com.translateme.alvaro.ui.components.SecondaryButton
import com.translateme.alvaro.ui.components.SecondaryContentWidth
import com.translateme.alvaro.ui.components.SummaryWordRow
import com.translateme.alvaro.ui.components.label
import com.translateme.alvaro.ui.theme.LocalAppColors
import com.translateme.alvaro.ui.theme.LocalAppSpacing
import com.translateme.alvaro.ui.theme.game
import kotlinx.collections.immutable.ImmutableList

data class GameSummaryUi(
    val mode: GameMode,
    val correct: ImmutableList<SummaryWordItem>,
    val failed: ImmutableList<SummaryWordItem>,
    val isVocabularyCompleted: Boolean,
)

/**
 * El resumen completo, sin contenedor. [padding] son los insets de la ventana. [snackbarHost] va debajo de la lista, para
 * que un aviso que no se quita solo no tape ni las palabras ni los botones.
 */
@Composable
fun GameSummaryContent(
    summary: GameSummaryUi,
    canPlayAgain: Boolean,
    onPlayAgainClick: () -> Unit,
    onBackClick: () -> Unit,
    padding: PaddingValues,
    snackbarHost: @Composable () -> Unit,
) {
    val name = stringResource(R.string.summary_title)
    val direction = LocalLayoutDirection.current
    val start = padding.calculateStartPadding(direction)
    val end = padding.calculateEndPadding(direction)
    val buttons = @Composable { modifier: Modifier -> Buttons(canPlayAgain, onPlayAgainClick, onBackClick, modifier) }
    Column(Modifier.fillMaxSize().semantics { paneTitle = name }) {
        // Los iconos claros de la barra de estado necesitan este fondo en todo el ancho, también con la cabecera fuera de la vista.
        Spacer(Modifier.fillMaxWidth().height(padding.calculateTopPadding()).background(LocalAppColors.current.gameSurface))
        when (LocalAppLayout.current) {
            AppLayout.COMPACT, AppLayout.MEDIUM -> {
                OneColumn(summary, padding, buttons) { Box(Modifier.padding(start = start, end = end)) { snackbarHost() } }
            }

            AppLayout.SHORT, AppLayout.EXPANDED -> {
                TwoColumns(summary, padding, buttons) { Box(Modifier.padding(end = end)) { snackbarHost() } }
            }
        }
    }
}

@Composable
private fun OneColumn(
    summary: GameSummaryUi,
    padding: PaddingValues,
    buttons: @Composable (Modifier) -> Unit,
    snackbarHost: @Composable () -> Unit,
) = Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
    val corner = CornerSize(0.dp)
    val sides = padding.sides()
    LazyColumn(
        modifier = Modifier.weight(1f).fillMaxWidth(),
        contentPadding = PaddingValues(bottom = LocalAppSpacing.current.l),
        verticalArrangement = Arrangement.spacedBy(LocalAppSpacing.current.s),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item { Header(summary, MaterialTheme.shapes.game.copy(topStart = corner, topEnd = corner), Modifier.fillMaxWidth(), sides) }
        words(summary, Modifier.padding(sides).then(SecondaryContentWidth))
    }
    snackbarHost()
    ButtonBar(Modifier.fillMaxWidth()) {
        buttons(Modifier.padding(bottom = padding.calculateBottomPadding()).padding(sides).then(SecondaryContentWidth))
    }
}

@Composable
private fun TwoColumns(
    summary: GameSummaryUi,
    padding: PaddingValues,
    buttons: @Composable (Modifier) -> Unit,
    snackbarHost: @Composable () -> Unit,
) = Row(Modifier.fillMaxSize()) {
    val bottom = padding.calculateBottomPadding()
    val rowModifier = Modifier.padding(padding.sides(touchesStart = false)).then(SecondaryContentWidth)
    Column(Modifier.weight(1f).fillMaxHeight()) {
        val start = padding.sides(touchesEnd = false)
        Surface(Modifier.weight(1f).fillMaxWidth(), color = LocalAppColors.current.gameSurface) {
            Box(contentAlignment = Alignment.Center) {
                Header(
                    summary = summary,
                    shape = RectangleShape,
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    sides = start,
                )
            }
        }
        ButtonBar(Modifier.fillMaxWidth()) { buttons(Modifier.padding(bottom = bottom).padding(start).then(SecondaryContentWidth)) }
    }
    Column(Modifier.weight(1f).fillMaxHeight().padding(bottom = bottom), horizontalAlignment = Alignment.CenterHorizontally) {
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(bottom = LocalAppSpacing.current.l),
            verticalArrangement = Arrangement.spacedBy(LocalAppSpacing.current.s),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            words(summary, rowModifier)
        }
        snackbarHost()
    }
}

@Composable
private fun Header(
    summary: GameSummaryUi,
    shape: Shape,
    modifier: Modifier,
    sides: PaddingValues,
) = Surface(modifier, shape, LocalAppColors.current.gameSurface, LocalAppColors.current.onGameSurface) {
    val typography = MaterialTheme.typography
    val colors = LocalAppColors.current
    val spacing = LocalAppSpacing.current
    Column(
        modifier = Modifier.padding(sides).padding(vertical = spacing.xl),
        verticalArrangement = Arrangement.spacedBy(spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val correct = summary.correct.size
        val failed = summary.failed.size
        Text(stringResource(summary.mode.label), textAlign = TextAlign.Center, style = typography.titleMedium)
        Text(
            text = pluralStringResource(R.plurals.game_score, correct, correct),
            modifier = Modifier.semantics { heading() },
            textAlign = TextAlign.Center,
            style = typography.displaySmall,
        )
        Text(
            text = pluralStringResource(R.plurals.summary_failed_count, failed, failed),
            color = colors.onGameSurfaceVariant,
            textAlign = TextAlign.Center,
            style = typography.bodyLarge,
        )
        if (summary.isVocabularyCompleted) {
            Text(
                text = stringResource(R.string.summary_vocabulary_completed),
                modifier = Modifier.padding(top = spacing.s),
                color = colors.gameAccent,
                textAlign = TextAlign.Center,
                style = typography.titleMedium,
            )
        }
    }
}

private fun LazyListScope.words(
    summary: GameSummaryUi,
    modifier: Modifier,
) {
    section(R.string.summary_failed, summary.failed, modifier)
    section(R.string.summary_correct, summary.correct, modifier)
}

private fun LazyListScope.section(
    @StringRes title: Int,
    words: ImmutableList<SummaryWordItem>,
    modifier: Modifier,
) {
    if (words.isEmpty()) return
    item {
        Text(
            text = stringResource(title),
            modifier = modifier.padding(top = LocalAppSpacing.current.l).semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
        )
    }
    items(words) { SummaryWordRow(it.term, it.translation, it.languageCode, it.isCorrect, modifier) }
}

@Composable
private fun ButtonBar(
    modifier: Modifier,
    content: @Composable () -> Unit,
) = Surface(modifier, color = MaterialTheme.colorScheme.surfaceContainer) {
    Box(contentAlignment = Alignment.TopCenter) { content() }
}

@Composable
private fun Buttons(
    canPlayAgain: Boolean,
    onPlayAgainClick: () -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier,
) = Column(modifier.padding(vertical = LocalAppSpacing.current.m), Arrangement.spacedBy(LocalAppSpacing.current.s)) {
    PrimaryButton(stringResource(R.string.summary_play_again), onPlayAgainClick, Modifier.fillMaxWidth(), enabled = canPlayAgain)
    SecondaryButton(stringResource(R.string.summary_back), onBackClick, Modifier.fillMaxWidth())
}
