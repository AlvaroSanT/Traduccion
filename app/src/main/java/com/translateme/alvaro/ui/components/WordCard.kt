package com.translateme.alvaro.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.domain.srs.MasteryLevel
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import com.translateme.alvaro.ui.theme.AppTheme
import com.translateme.alvaro.ui.theme.LocalAppSpacing

private val CardMinHeight = 68.dp
private val SelectedBorderWidth = 2.dp
private const val MAX_LINES = 2

/**
 * Una palabra del vocabulario. [languageCode] es su idioma: TalkBack lee el término en él. [isSelected], si su detalle
 * se ve al lado.
 */
@Composable
fun WordCard(
    term: String,
    translation: String,
    partOfSpeech: PartOfSpeech?,
    masteryLevel: MasteryLevel,
    languageCode: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
) {
    val spacing = LocalAppSpacing.current
    val typography = MaterialTheme.typography
    val secondaryColor = MaterialTheme.colorScheme.onSurfaceVariant
    val termInItsLanguage = AnnotatedString(term, SpanStyle(localeList = LocaleList(languageCode)))
    val type = partOfSpeech?.let { stringResource(it.label) }
    val spokenDetails = listOfNotNull(translation, type, stringResource(masteryLevel.label)).joinToString(separator = "") { ", $it" }
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        modifier =
            modifier.semantics {
                role = Role.Button
                // Si no lo está no se dice: fuera de los dos paneles nunca hay ninguna seleccionada.
                if (isSelected) selected = true
            },
        shape = MaterialTheme.shapes.medium,
        color = if (isSelected) colors.primaryContainer else colors.surfaceBright,
        contentColor = colors.onSurface,
        border = if (isSelected) BorderStroke(SelectedBorderWidth, colors.primary) else null,
    ) {
        Row(
            modifier =
                Modifier
                    // Un solo elemento, y con el tipo antes que el estado, al revés de como se ven.
                    .clearAndSetSemantics {
                        text =
                            buildAnnotatedString {
                                append(termInItsLanguage)
                                append(spokenDetails)
                            }
                    }.fillMaxWidth()
                    .heightIn(min = CardMinHeight)
                    .padding(horizontal = spacing.l, vertical = spacing.m),
            horizontalArrangement = Arrangement.spacedBy(spacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(spacing.xs)) {
                Text(termInItsLanguage, overflow = TextOverflow.Ellipsis, maxLines = MAX_LINES, style = typography.titleMedium)
                Text(
                    text = translation,
                    color = secondaryColor,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = MAX_LINES,
                    style = typography.bodyMedium,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs), horizontalAlignment = Alignment.End) {
                MasteryChip(masteryLevel)
                if (type != null) Text(type, color = secondaryColor, style = typography.bodySmall)
            }
        }
    }
}

@ComponentPreviews
@Composable
private fun WordCardPreview() {
    AppTheme {
        Surface {
            Column(
                modifier = Modifier.padding(LocalAppSpacing.current.l),
                verticalArrangement = Arrangement.spacedBy(LocalAppSpacing.current.s),
            ) {
                WordCard("Umweg", "rodeo", PartOfSpeech.NOUN, MasteryLevel.REVIEW, languageCode = "de", onClick = {})
                WordCard(
                    term = "übersetzen",
                    translation = "traducir",
                    partOfSpeech = PartOfSpeech.VERB,
                    masteryLevel = MasteryLevel.MASTERED,
                    languageCode = "de",
                    onClick = {},
                    isSelected = true,
                )
                WordCard("doch", "sí", partOfSpeech = null, MasteryLevel.NEW, languageCode = "de", onClick = {})
                WordCard(
                    term = "guten Morgen",
                    translation = "buenos días",
                    partOfSpeech = PartOfSpeech.OTHER,
                    masteryLevel = MasteryLevel.LEARNING,
                    languageCode = "de",
                    onClick = {},
                )
            }
        }
    }
}
