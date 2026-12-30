package com.translateme.alvaro.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.translateme.alvaro.R
import com.translateme.alvaro.ui.theme.AppTheme
import com.translateme.alvaro.ui.theme.LocalAppColors
import com.translateme.alvaro.ui.theme.LocalAppSpacing
import com.translateme.alvaro.ui.theme.tabularNumbers

val GameTopBarHeight = 56.dp
val TimeBarHeight = 12.dp

/** Con estos segundos o menos, la cuenta atrás cambia de aspecto. */
const val LAST_SECONDS = 5

private const val BONUS_MILLIS = 300
private val BonusRise = 8.dp
private val HeartSize = 28.dp
private const val LIFE_LOST_MILLIS = 300
private const val LIFE_LOST_SCALE = 1.3f
private val OptionIconSize = 24.dp
private const val OPTION_MAX_LINES = 2
private const val OPTION_COLOR_MILLIS = 150
private const val SURRENDER_CONTAINER_ALPHA = 0.14f

/** La cabecera de la partida, sobre `gameSurface`. [marker] es el del modo: vidas o segundos. [bonus] sale a su lado, sin moverlo. */
@Composable
fun GameTopBar(
    score: Int,
    onSurrenderClick: () -> Unit,
    modifier: Modifier = Modifier,
    bonus: @Composable () -> Unit = {},
    marker: @Composable () -> Unit,
) = Row(modifier.fillMaxWidth().heightIn(min = GameTopBarHeight), verticalAlignment = Alignment.CenterVertically) {
    val onGameSurface = LocalAppColors.current.onGameSurface
    Box(Modifier.weight(1f)) {
        IconButton(
            onClick = onSurrenderClick,
            modifier = Modifier.size(48.dp),
            colors =
                IconButtonDefaults.iconButtonColors(
                    containerColor = onGameSurface.copy(alpha = SURRENDER_CONTAINER_ALPHA),
                    contentColor = onGameSurface,
                ),
        ) {
            Icon(painterResource(R.drawable.ic_flag_filled), contentDescription = stringResource(R.string.game_surrender))
        }
        // A la izquierda siempre hay sitio: a la derecha, los aciertos crecen.
        Box(Modifier.align(Alignment.CenterEnd).padding(end = LocalAppSpacing.current.xs)) { bonus() }
    }
    marker()
    val spokenScore = pluralStringResource(R.plurals.game_score, score, score)
    Row(
        modifier = Modifier.weight(1f).clearAndSetSemantics { contentDescription = spokenScore },
        horizontalArrangement = Arrangement.spacedBy(LocalAppSpacing.current.xs, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = onGameSurface)
        Text("$score", color = onGameSurface, style = MaterialTheme.typography.headlineSmall)
    }
}

/** Las vidas que quedan. Las perdidas dejan su hueco vacío, para que las demás no se muevan. */
@Composable
fun LivesIndicator(
    remaining: Int,
    total: Int,
    modifier: Modifier = Modifier,
) {
    val spokenLives = pluralStringResource(R.plurals.game_lives, total, remaining, total)
    Row(
        modifier = modifier.clearAndSetSemantics { contentDescription = spokenLives },
        horizontalArrangement = Arrangement.spacedBy(LocalAppSpacing.current.xs),
    ) {
        repeat(total) { index -> Heart(isLeft = index < remaining) }
    }
}

/** Al perderse, crece y se desvanece. */
@Composable
private fun Heart(isLeft: Boolean) {
    val lost by animateFloatAsState(if (isLeft) 0f else 1f, tween(LIFE_LOST_MILLIS))
    Icon(
        painter = painterResource(R.drawable.ic_favorite_filled),
        contentDescription = null,
        modifier =
            Modifier.size(HeartSize).graphicsLayer {
                val scale = lerp(1f, LIFE_LOST_SCALE, lost)
                scaleX = scale
                scaleY = scale
                alpha = 1f - lost
            },
        tint = LocalAppColors.current.onGameSurface,
    )
}

/** Los segundos que quedan. En los últimos van en una píldora, y TalkBack avisa una sola vez. */
@Composable
fun SecondsIndicator(
    seconds: Int,
    isRunningOut: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = LocalAppColors.current
    val warning = if (isRunningOut) pluralStringResource(R.plurals.game_last_seconds, LAST_SECONDS, LAST_SECONDS) else null
    // El aviso no va en el texto, que cambia cada segundo y se anunciaría cada vez.
    Box(
        modifier.semantics {
            liveRegion = LiveRegionMode.Polite
            if (warning != null) contentDescription = warning
        },
    ) {
        Text(
            text = stringResource(R.string.game_seconds, seconds),
            modifier =
                Modifier
                    .background(if (isRunningOut) colors.gameAccent else Color.Transparent, CircleShape)
                    .padding(horizontal = LocalAppSpacing.current.m),
            color = if (isRunningOut) colors.onGameAccent else colors.onGameSurface,
            maxLines = 1,
            style = MaterialTheme.typography.headlineSmall.tabularNumbers,
        )
    }
}

/** Lo que suma un acierto. Aparece y sube. */
@Composable
fun TimeBonus(
    seconds: Int,
    modifier: Modifier = Modifier,
) {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(Unit) { shown.animateTo(1f, tween(BONUS_MILLIS)) }
    Text(
        text = stringResource(R.string.game_time_bonus, seconds),
        modifier =
            modifier.graphicsLayer {
                alpha = shown.value
                translationY = lerp(BonusRise.toPx(), 0f, shown.value)
            },
        color = LocalAppColors.current.gameAccent,
        softWrap = false,
        maxLines = 1,
        style = MaterialTheme.typography.titleMedium,
    )
}

/** El tiempo que queda, de 0 a 1. Es una función para que, en cada fotograma, solo se vuelva a dibujar. */
@Composable
fun TimeBar(
    progress: () -> Float,
    isRunningOut: Boolean,
    modifier: Modifier = Modifier,
) = LinearProgressIndicator(
    progress = progress,
    modifier = modifier.fillMaxWidth().height(TimeBarHeight),
    color = LocalAppColors.current.run { if (isRunningOut) gameAccent else onGameSurface },
    trackColor = LocalAppColors.current.gameTrack,
    strokeCap = StrokeCap.Round,
    gapSize = 0.dp,
    drawStopIndicator = {},
)

enum class AnswerOptionState { AVAILABLE, CORRECT, INCORRECT, LOCKED }

/** Una opción de respuesta. Solo se puede tocar si está [AnswerOptionState.AVAILABLE]. */
@Composable
fun AnswerOptionButton(
    text: String,
    state: AnswerOptionState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalAppSpacing.current
    val look = state.look()
    val container by animateColorAsState(look.container, tween(OPTION_COLOR_MILLIS))
    val border by animateColorAsState(look.border, tween(OPTION_COLOR_MILLIS))
    val content by animateColorAsState(look.content, tween(OPTION_COLOR_MILLIS))
    Surface(
        onClick = onClick,
        modifier = modifier.semantics { role = Role.Button },
        enabled = state == AnswerOptionState.AVAILABLE,
        shape = MaterialTheme.shapes.large,
        color = container,
        contentColor = content,
        border = BorderStroke(2.dp, border),
    ) {
        Box(Modifier.fillMaxWidth().padding(horizontal = spacing.l, vertical = spacing.s), Alignment.Center) {
            if (look.icon != null) {
                Icon(painterResource(look.icon), contentDescription = null, Modifier.align(Alignment.CenterStart).size(OptionIconSize))
            }
            Text(
                text = text,
                // El sitio del icono está siempre: al salir, el texto no se mueve.
                modifier = Modifier.padding(horizontal = OptionIconSize + spacing.s),
                textAlign = TextAlign.Center,
                overflow = TextOverflow.Ellipsis,
                // Con la fuente grande crece lo que haga falta, para que no se corte.
                maxLines = if (LocalDensity.current.fontScale > 1f) Int.MAX_VALUE else OPTION_MAX_LINES,
                style = MaterialTheme.typography.titleMedium,
            )
        }
    }
}

private data class OptionLook(
    val container: Color,
    val border: Color,
    val content: Color,
    @param:DrawableRes val icon: Int? = null,
)

@Composable
private fun AnswerOptionState.look(): OptionLook {
    val colors = MaterialTheme.colorScheme
    val appColors = LocalAppColors.current
    return when (this) {
        AnswerOptionState.AVAILABLE -> {
            OptionLook(colors.surfaceBright, colors.outlineVariant, colors.onSurface)
        }

        AnswerOptionState.CORRECT -> {
            OptionLook(appColors.successContainer, appColors.success, appColors.onSuccessContainer, R.drawable.ic_check)
        }

        AnswerOptionState.INCORRECT -> {
            OptionLook(colors.errorContainer, colors.error, colors.onErrorContainer, R.drawable.ic_close)
        }

        AnswerOptionState.LOCKED -> {
            OptionLook(colors.surfaceContainer, colors.outlineVariant, colors.onSurfaceVariant)
        }
    }
}

@ComponentPreviews
@Composable
private fun AnswerOptionButtonPreview() {
    AppTheme {
        Surface {
            Column(
                modifier = Modifier.padding(LocalAppSpacing.current.l),
                verticalArrangement = Arrangement.spacedBy(LocalAppSpacing.current.m),
            ) {
                AnswerOptionButton("puente", AnswerOptionState.AVAILABLE, onClick = {})
                AnswerOptionButton("rodeo", AnswerOptionState.CORRECT, onClick = {})
                AnswerOptionButton("esquina", AnswerOptionState.INCORRECT, onClick = {})
                AnswerOptionButton("dar un rodeo muy largo y lento", AnswerOptionState.LOCKED, onClick = {})
            }
        }
    }
}

@ComponentPreviews
@Composable
private fun GameTopBarPreview() {
    AppTheme {
        Surface(color = LocalAppColors.current.gameSurface) {
            Column(Modifier.padding(LocalAppSpacing.current.l)) {
                GameTopBar(score = 12, onSurrenderClick = {}) { LivesIndicator(remaining = 2, total = 3) }
                TimeBar(progress = { 0.6f }, isRunningOut = false)
            }
        }
    }
}

@ComponentPreviews
@Composable
private fun LastSecondsPreview() {
    AppTheme {
        Surface(color = LocalAppColors.current.gameSurface) {
            Column(Modifier.padding(LocalAppSpacing.current.l)) {
                GameTopBar(score = 12, onSurrenderClick = {}, bonus = { TimeBonus(3) }) { SecondsIndicator(4, isRunningOut = true) }
                TimeBar(progress = { 0.27f }, isRunningOut = true)
            }
        }
    }
}
