package com.translateme.alvaro.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.R
import com.translateme.alvaro.ui.theme.AppTheme
import com.translateme.alvaro.ui.theme.LocalAppSpacing

private val RowMinHeight = 56.dp

/** Un idioma que se puede elegir. Los de estudio llevan su número de palabras, y el activo, una marca. */
@Composable
fun LanguageRow(
    language: LanguageUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    wordCount: Int? = null,
    isActive: Boolean = false,
) {
    val spacing = LocalAppSpacing.current
    val colors = MaterialTheme.colorScheme
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = if (isActive) colors.primaryContainer else colors.surfaceBright,
        contentColor = colors.onSurface,
    ) {
        Row(
            modifier =
                Modifier
                    .clickable(role = Role.Button, onClick = onClick)
                    // Si no lo es no se dice: la primera vez nunca hay ninguno.
                    .then(if (isActive) Modifier.semantics { selected = true } else Modifier)
                    .fillMaxWidth()
                    .heightIn(min = RowMinHeight)
                    .padding(horizontal = spacing.l, vertical = spacing.m),
            horizontalArrangement = Arrangement.spacedBy(spacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(language.displayName, style = MaterialTheme.typography.bodyLarge)
                if (wordCount != null) {
                    Text(
                        text = pluralStringResource(R.plurals.word_count, wordCount, wordCount),
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (isActive) Icon(painterResource(R.drawable.ic_check), contentDescription = null, tint = colors.primary)
        }
    }
}

@ComponentPreviews
@Composable
private fun LanguageRowPreview() {
    AppTheme {
        Surface {
            Column(
                modifier = Modifier.padding(LocalAppSpacing.current.l),
                verticalArrangement = Arrangement.spacedBy(LocalAppSpacing.current.s),
            ) {
                LanguageRow(LanguageUi("de", "Alemán"), onClick = {}, wordCount = 128, isActive = true)
                LanguageRow(LanguageUi("fr", "Francés"), onClick = {}, wordCount = 1)
                LanguageRow(LanguageUi("it", "Italiano"), onClick = {})
            }
        }
    }
}
