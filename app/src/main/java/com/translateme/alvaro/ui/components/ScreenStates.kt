package com.translateme.alvaro.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.R
import com.translateme.alvaro.ui.theme.AppTheme
import com.translateme.alvaro.ui.theme.LocalAppSpacing

private val MessageMaxWidth = 280.dp

/**
 * Icono, texto y acción opcional. Ocupa lo que mide: quien lo usa lo centra y le da scroll, como hace [FullScreen].
 * [minTextLines] reserva sitio para que un texto corto no cambie la altura del icono.
 */
@Composable
fun EmptyState(
    @DrawableRes icon: Int,
    text: String,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onActionClick: () -> Unit = {},
    minTextLines: Int = 1,
) {
    val colors = MaterialTheme.colorScheme
    val spacing = LocalAppSpacing.current
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier.size(112.dp).background(colors.primaryContainer, MaterialTheme.shapes.extraLarge),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(52.dp), tint = colors.primary)
        }
        Message(text, minTextLines)
        if (actionText != null) SecondaryButton(actionText, onActionClick)
    }
}

@Composable
fun FullScreenLoading(
    modifier: Modifier = Modifier,
    text: String? = null,
) {
    FullScreen(modifier) {
        CircularProgressIndicator()
        if (text != null) Message(text)
    }
}

@Composable
fun FullScreenError(
    message: String,
    onRetryClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FullScreen(modifier) {
        Message(message)
        PrimaryButton(stringResource(R.string.retry), onRetryClick)
    }
}

/** Contenido centrado que pasa a tener scroll si no cabe. */
@Composable
fun FullScreen(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val spacing = LocalAppSpacing.current
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(spacing.l),
            verticalArrangement = Arrangement.spacedBy(spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    }
}

@Composable
private fun Message(
    text: String,
    minLines: Int = 1,
) {
    Text(
        text = text,
        modifier = Modifier.widthIn(max = MessageMaxWidth),
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        minLines = minLines,
        style = MaterialTheme.typography.bodyLarge,
    )
}

@ComponentPreviews
@Composable
private fun EmptyStatePreview() {
    AppTheme {
        Surface {
            Column(
                modifier = Modifier.padding(LocalAppSpacing.current.l),
                verticalArrangement = Arrangement.spacedBy(LocalAppSpacing.current.xxl),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                EmptyState(R.drawable.ic_search, text = "Aquí verás tus amigos, tus últimas partidas y tus récords.")
                EmptyState(R.drawable.ic_search, text = "Ninguna palabra coincide", actionText = "Quitar filtros")
            }
        }
    }
}

@ComponentPreviews
@Composable
private fun FullScreenLoadingPreview() {
    AppTheme { Surface { FullScreenLoading() } }
}

@ComponentPreviews
@Composable
private fun FullScreenLoadingWithTextPreview() {
    AppTheme { Surface { FullScreenLoading(text = "Preparando tu cuenta") } }
}

@ComponentPreviews
@Composable
private fun FullScreenErrorPreview() {
    AppTheme { Surface { FullScreenError(message = "No se ha podido preparar tu cuenta.", onRetryClick = {}) } }
}
