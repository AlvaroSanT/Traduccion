package com.translateme.alvaro.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.ui.theme.AppTheme
import com.translateme.alvaro.ui.theme.LocalAppSpacing

private val RowMinHeight = 56.dp

/** Un idioma que se puede elegir. */
@Composable
fun LanguageRow(
    language: LanguageUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalAppSpacing.current
    Surface(modifier, MaterialTheme.shapes.medium, MaterialTheme.colorScheme.surfaceBright) {
        Box(
            modifier =
                Modifier
                    .clickable(role = Role.Button, onClick = onClick)
                    .fillMaxWidth()
                    .heightIn(min = RowMinHeight)
                    .padding(horizontal = spacing.l, vertical = spacing.m),
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(language.displayName, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@ComponentPreviews
@Composable
private fun LanguageRowPreview() {
    AppTheme { Surface { LanguageRow(LanguageUi("de", "Alemán"), onClick = {}, Modifier.padding(LocalAppSpacing.current.l)) } }
}
