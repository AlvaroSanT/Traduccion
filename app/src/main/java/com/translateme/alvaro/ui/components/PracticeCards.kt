package com.translateme.alvaro.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.R
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.ui.theme.AppTheme
import com.translateme.alvaro.ui.theme.ColorPair
import com.translateme.alvaro.ui.theme.LocalAppColors
import com.translateme.alvaro.ui.theme.LocalAppSpacing

private val ModeCardMinHeight = 168.dp
private val ModeIconSize = 40.dp

/** Aviso de palabras pendientes. Solo informa: no se puede tocar. */
@Composable
fun DueWordsCard(
    count: Int,
    modifier: Modifier = Modifier,
) = NoticeCard(R.drawable.ic_event_repeat, pluralStringResource(R.plurals.practice_due_words, count, count), modifier)

/** Aviso de que aún no se puede jugar. Solo informa: no se puede tocar. */
@Composable
fun MissingWordsCard(
    count: Int,
    modifier: Modifier = Modifier,
) = NoticeCard(R.drawable.ic_menu_book, pluralStringResource(R.plurals.practice_missing_words, count, count), modifier)

@Composable
private fun NoticeCard(
    @DrawableRes icon: Int,
    text: String,
    modifier: Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val spacing = LocalAppSpacing.current
    Surface(
        modifier = modifier.semantics(mergeDescendants = true) {},
        shape = MaterialTheme.shapes.large,
        color = colors.tertiaryContainer,
        contentColor = colors.onTertiaryContainer,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(spacing.l),
            horizontalArrangement = Arrangement.spacedBy(spacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(icon), contentDescription = null)
            Text(text, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** Un modo de juego: tocarlo empieza la partida. */
@Composable
fun GameModeCard(
    mode: GameMode,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val spacing = LocalAppSpacing.current
    val colors = if (enabled) LocalAppColors.current.run { ColorPair(gameSurface, onGameSurface) } else disabledColors()
    Surface(
        onClick = onClick,
        modifier = modifier.semantics { role = Role.Button },
        enabled = enabled,
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.container,
        contentColor = colors.content,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(min = ModeCardMinHeight).padding(spacing.xl),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Icon(painterResource(mode.icon), contentDescription = null, modifier = Modifier.size(ModeIconSize))
            Column(Modifier.padding(top = spacing.l), Arrangement.spacedBy(spacing.xs)) {
                Text(stringResource(mode.label), style = MaterialTheme.typography.headlineSmall)
                Text(description, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

internal val GameMode.label: Int
    get() =
        when (this) {
            GameMode.SURVIVAL -> R.string.game_survival
            GameMode.TIME_ATTACK -> R.string.game_time_attack
        }

@get:DrawableRes
private val GameMode.icon: Int
    get() =
        when (this) {
            GameMode.SURVIVAL -> R.drawable.ic_favorite
            GameMode.TIME_ATTACK -> R.drawable.ic_timer
        }

@Composable
private fun disabledColors(): ColorPair {
    val color = MaterialTheme.colorScheme.onSurface
    return ColorPair(color.copy(alpha = DISABLED_CONTAINER_ALPHA), color.copy(alpha = DISABLED_CONTENT_ALPHA))
}

@ComponentPreviews
@Composable
private fun DueWordsCardPreview() {
    AppTheme { Surface { DueWordsCard(count = 12, Modifier.padding(LocalAppSpacing.current.l)) } }
}

@ComponentPreviews
@Composable
private fun MissingWordsCardPreview() {
    AppTheme { Surface { MissingWordsCard(count = 3, Modifier.padding(LocalAppSpacing.current.l)) } }
}

@ComponentPreviews
@Composable
private fun GameModeCardPreview() {
    AppTheme {
        Surface {
            Column(
                modifier = Modifier.padding(LocalAppSpacing.current.l),
                verticalArrangement = Arrangement.spacedBy(LocalAppSpacing.current.m),
            ) {
                GameModeCard(GameMode.SURVIVAL, "3 vidas, sin tiempo", onClick = {})
                GameModeCard(GameMode.TIME_ATTACK, "15 s y +3 s por acierto", onClick = {})
                GameModeCard(GameMode.SURVIVAL, "3 vidas, sin tiempo", onClick = {}, enabled = false)
            }
        }
    }
}
