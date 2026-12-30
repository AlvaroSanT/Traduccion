package com.translateme.alvaro.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.R
import com.translateme.alvaro.domain.srs.MasteryLevel
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import com.translateme.alvaro.ui.theme.AppTheme
import com.translateme.alvaro.ui.theme.LocalAppColors
import com.translateme.alvaro.ui.theme.LocalAppSpacing
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

/** Estado SRS de una palabra, solo de lectura. */
@Composable
fun MasteryChip(
    level: MasteryLevel,
    modifier: Modifier = Modifier,
) {
    val mastery = LocalAppColors.current.mastery
    val colors =
        when (level) {
            MasteryLevel.NEW -> mastery.new
            MasteryLevel.LEARNING -> mastery.learning
            MasteryLevel.REVIEW -> mastery.review
            MasteryLevel.MASTERED -> mastery.mastered
        }
    Text(
        text = stringResource(level.label),
        modifier =
            modifier
                .background(colors.container, MaterialTheme.shapes.extraSmall)
                .padding(horizontal = 10.dp, vertical = 3.dp),
        color = colors.content,
        style = MaterialTheme.typography.labelSmall,
    )
}

/** Filtro por estado SRS. No usa los colores del estado, para que se vea qué está marcado. */
@Composable
fun MasteryFilterChip(
    level: MasteryLevel,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SelectableChip(
        text = stringResource(level.label),
        selected = selected,
        onClick = onClick,
        minHeight = 36.dp,
        hasCheck = true,
        modifier = modifier,
    )
}

/** Tipo de palabra. Quien lo usa lo desmarca si se vuelve a tocar. */
@Composable
fun PartOfSpeechChip(
    partOfSpeech: PartOfSpeech,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SelectableChip(
        text = stringResource(partOfSpeech.label),
        selected = selected,
        onClick = onClick,
        minHeight = 40.dp,
        hasCheck = false,
        modifier = modifier,
    )
}

/** Traducciones para elegir una. */
@Composable
fun CandidateList(
    translations: ImmutableList<String>,
    selectedIndex: Int?,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(LocalAppSpacing.current.s),
        verticalArrangement = Arrangement.spacedBy(LocalAppSpacing.current.xs),
    ) {
        translations.forEachIndexed { index, translation ->
            val selected = index == selectedIndex
            FilterChip(
                selected = selected,
                onClick = { onSelect(index) },
                label = { Text(text = translation, style = MaterialTheme.typography.labelLarge) },
                modifier = Modifier.heightIn(min = 44.dp),
                leadingIcon = checkIcon.takeIf { selected },
                shape = MaterialTheme.shapes.medium,
                colors =
                    FilterChipDefaults.filterChipColors(
                        containerColor = colors.primaryContainer,
                        labelColor = colors.onPrimaryContainer,
                        selectedContainerColor = colors.primary,
                        selectedLabelColor = colors.onPrimary,
                        selectedLeadingIconColor = colors.onPrimary,
                    ),
                border = null,
            )
        }
    }
}

private val checkIcon: @Composable () -> Unit = {
    Icon(painterResource(R.drawable.ic_check), contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize))
}

@Composable
private fun SelectableChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    minHeight: Dp,
    hasCheck: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text = text, style = MaterialTheme.typography.labelMedium) },
        modifier = modifier.heightIn(min = minHeight),
        leadingIcon = checkIcon.takeIf { selected && hasCheck },
        shape = MaterialTheme.shapes.small,
        colors =
            FilterChipDefaults.filterChipColors(
                labelColor = colors.onSurface,
                selectedContainerColor = colors.primaryContainer,
                selectedLabelColor = colors.onPrimaryContainer,
                selectedLeadingIconColor = colors.onPrimaryContainer,
            ),
        border =
            FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = selected,
                borderColor = colors.outline,
                selectedBorderColor = Color.Transparent,
            ),
    )
}

@get:StringRes
internal val MasteryLevel.label: Int
    get() =
        when (this) {
            MasteryLevel.NEW -> R.string.mastery_new
            MasteryLevel.LEARNING -> R.string.mastery_learning
            MasteryLevel.REVIEW -> R.string.mastery_review
            MasteryLevel.MASTERED -> R.string.mastery_mastered
        }

@get:StringRes
internal val PartOfSpeech.label: Int
    get() =
        when (this) {
            PartOfSpeech.NOUN -> R.string.part_of_speech_noun
            PartOfSpeech.VERB -> R.string.part_of_speech_verb
            PartOfSpeech.ADJECTIVE -> R.string.part_of_speech_adjective
            PartOfSpeech.ADVERB -> R.string.part_of_speech_adverb
            PartOfSpeech.OTHER -> R.string.part_of_speech_other
        }

@ComponentPreviews
@Composable
private fun MasteryChipPreview() {
    AppTheme {
        Surface {
            Column(
                modifier = Modifier.padding(LocalAppSpacing.current.l),
                verticalArrangement = Arrangement.spacedBy(LocalAppSpacing.current.s),
            ) {
                MasteryLevel.entries.forEach { MasteryChip(it) }
            }
        }
    }
}

/** Los dos primeros, marcados. */
@ComponentPreviews
@Composable
private fun MasteryFilterChipPreview() {
    AppTheme {
        Surface {
            FlowRow(
                modifier = Modifier.padding(LocalAppSpacing.current.l),
                horizontalArrangement = Arrangement.spacedBy(LocalAppSpacing.current.s),
            ) {
                MasteryLevel.entries.forEach { MasteryFilterChip(it, selected = it <= MasteryLevel.LEARNING, onClick = {}) }
            }
        }
    }
}

/** El primero, marcado. */
@ComponentPreviews
@Composable
private fun PartOfSpeechChipPreview() {
    AppTheme {
        Surface {
            FlowRow(
                modifier = Modifier.padding(LocalAppSpacing.current.l),
                horizontalArrangement = Arrangement.spacedBy(LocalAppSpacing.current.s),
            ) {
                PartOfSpeech.entries.forEach { PartOfSpeechChip(it, selected = it == PartOfSpeech.NOUN, onClick = {}) }
            }
        }
    }
}

/** La primera, elegida. */
@ComponentPreviews
@Composable
private fun CandidateListPreview() {
    AppTheme {
        Surface {
            CandidateList(
                translations = persistentListOf("rodeo", "desvío", "camino más largo de lo normal"),
                selectedIndex = 0,
                onSelect = {},
                modifier = Modifier.padding(LocalAppSpacing.current.l),
            )
        }
    }
}
