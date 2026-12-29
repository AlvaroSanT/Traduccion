package com.translateme.alvaro.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.ui.theme.AppTheme
import com.translateme.alvaro.ui.theme.LocalAppSpacing
import com.translateme.alvaro.ui.theme.full

private val ButtonMinHeight = 48.dp

/** El idioma activo. */
@Composable
fun LanguageButton(
    language: LanguageUi,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalAppSpacing.current
    Surface(
        onClick = onClick,
        modifier = modifier.semantics { role = Role.Button },
        shape = MaterialTheme.shapes.full,
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Box(
            modifier = Modifier.heightIn(min = ButtonMinHeight).padding(horizontal = spacing.l, vertical = spacing.s),
            contentAlignment = Alignment.Center,
        ) {
            Text(language.displayName, style = MaterialTheme.typography.titleMedium)
        }
    }
}

@ComponentPreviews
@Composable
private fun LanguageButtonPreview() {
    AppTheme { Surface { LanguageButton(LanguageUi("de", "Alemán"), onClick = {}, Modifier.padding(LocalAppSpacing.current.l)) } }
}
