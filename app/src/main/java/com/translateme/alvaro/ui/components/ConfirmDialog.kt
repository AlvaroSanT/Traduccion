package com.translateme.alvaro.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogWindowProvider
import com.translateme.alvaro.ui.theme.AppTheme
import com.translateme.alvaro.ui.theme.LocalAppSpacing

private val MaxWidth = 360.dp

/** El velo de diálogos y sheets. */
const val SCRIM_ALPHA = 0.55f

@Immutable
data class DialogAction(
    val text: String,
    val isDestructive: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * Los botones salen de arriba abajo en el orden de [actions], y el primero es el principal. Va primero la acción segura,
 * o la destructiva si es justo la que se ha pedido ("Borrar").
 */
@Composable
fun ConfirmDialog(
    title: String,
    actions: List<DialogAction>,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    text: String? = null,
) {
    Dialog(onDismissRequest = onDismissRequest) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(SCRIM_ALPHA) }
        ConfirmDialogContent(title = title, text = text, actions = actions, modifier = modifier)
    }
}

@Composable
private fun ConfirmDialogContent(
    title: String,
    text: String?,
    actions: List<DialogAction>,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val spacing = LocalAppSpacing.current
    Surface(
        modifier = modifier.widthIn(max = MaxWidth).semantics { paneTitle = title },
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.surfaceBright,
        contentColor = colors.onSurface,
    ) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(spacing.xl)) {
            Text(text = title, modifier = Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
            if (text != null) {
                Text(
                    text = text,
                    modifier = Modifier.padding(top = spacing.m),
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            Column(
                modifier = Modifier.padding(top = spacing.xl),
                verticalArrangement = Arrangement.spacedBy(spacing.s),
            ) {
                actions.forEachIndexed { index, action ->
                    if (index == 0) {
                        PrimaryButton(action.text, action.onClick, Modifier.fillMaxWidth(), isDestructive = action.isDestructive)
                    } else {
                        AppTextButton(action.text, action.onClick, Modifier.fillMaxWidth(), isDestructive = action.isDestructive)
                    }
                }
            }
        }
    }
}

/** La acción segura, arriba. */
@ComponentPreviews
@Composable
private fun ConfirmDialogPreview() {
    AppTheme {
        ConfirmDialogContent(
            title = "Perderás todo tu vocabulario",
            text = "Si cierras sesión, tus palabras y tu progreso se borrarán y no podrás recuperarlos.",
            actions =
                listOf(
                    DialogAction("Vincular con Google") {},
                    DialogAction("Cerrar sesión y borrar", isDestructive = true) {},
                    DialogAction("Cancelar") {},
                ),
        )
    }
}

/** La acción destructiva es la que se ha pedido. */
@ComponentPreviews
@Composable
private fun DestructiveConfirmDialogPreview() {
    AppTheme {
        ConfirmDialogContent(
            title = "¿Borrar todo el vocabulario de Alemán?",
            text = null,
            actions = listOf(DialogAction("Borrar", isDestructive = true) {}, DialogAction("Cancelar") {}),
        )
    }
}
