package com.translateme.alvaro.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.R
import com.translateme.alvaro.ui.theme.AppTheme
import com.translateme.alvaro.ui.theme.LocalAppSpacing
import com.translateme.alvaro.ui.theme.full

private val ButtonMinHeight = 48.dp

private val IndicatorSize = 16.dp
private val IndicatorStroke = 2.dp

/** El idioma activo. Mientras se descarga lleva un indicador, sin porcentaje porque ML Kit no lo dice. */
@Composable
fun LanguageButton(
    language: LanguageUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isDownloading: Boolean = false,
) {
    val downloading = stringResource(R.string.language_downloading)
    val spacing = LocalAppSpacing.current
    Surface(
        onClick = onClick,
        modifier =
            modifier.semantics {
                role = Role.Button
                if (isDownloading) stateDescription = downloading
            },
        shape = MaterialTheme.shapes.full,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Row(
            modifier = Modifier.heightIn(min = ButtonMinHeight).padding(horizontal = spacing.l, vertical = spacing.s),
            horizontalArrangement = Arrangement.spacedBy(spacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(language.displayName, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium)
            if (isDownloading) {
                CircularProgressIndicator(
                    // Ya lo dice el botón.
                    modifier = Modifier.size(IndicatorSize).clearAndSetSemantics {},
                    color = LocalContentColor.current,
                    strokeWidth = IndicatorStroke,
                )
            }
        }
    }
}

@ComponentPreviews
@Composable
private fun LanguageButtonPreview() {
    AppTheme { Surface { LanguageButton(LanguageUi("de", "Alemán"), onClick = {}, Modifier.padding(LocalAppSpacing.current.l)) } }
}

@ComponentPreviews
@Composable
private fun DownloadingLanguageButtonPreview() {
    AppTheme {
        Surface {
            LanguageButton(LanguageUi("de", "Alemán"), onClick = {}, Modifier.padding(LocalAppSpacing.current.l), isDownloading = true)
        }
    }
}
