package com.translateme.alvaro.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.R
import com.translateme.alvaro.ui.theme.AppTheme
import com.translateme.alvaro.ui.theme.LocalAppColors
import com.translateme.alvaro.ui.theme.LocalAppSpacing

private val ButtonHeight = 52.dp

/** El de Material para el FAB extendido. Sirve para dejarle hueco al final de lo que tiene debajo. */
internal val AddButtonHeight = 56.dp
internal const val DISABLED_CONTAINER_ALPHA = 0.12f
internal const val DISABLED_CONTENT_ALPHA = 0.55f

/** [isDestructive] solo si borrar es justo lo que se ha pedido: en los demás casos va en [AppTextButton]. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isDestructive: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    BaseButton(
        text = text,
        onClick = onClick,
        colors =
            if (isDestructive) {
                filledColors(container = colors.error, content = colors.onError)
            } else {
                filledColors(container = colors.primary, content = colors.onPrimary)
            },
        modifier = modifier,
        enabled = enabled,
    )
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    BaseButton(
        text = text,
        onClick = onClick,
        colors = filledColors(container = colors.primaryContainer, content = colors.onPrimaryContainer),
        modifier = modifier,
        enabled = enabled,
    )
}

@Composable
fun AppTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isDestructive: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    BaseButton(
        text = text,
        onClick = onClick,
        colors =
            ButtonDefaults.textButtonColors(
                contentColor = if (isDestructive) colors.error else colors.primary,
                disabledContentColor = colors.onSurface.copy(alpha = DISABLED_CONTENT_ALPHA),
            ),
        modifier = modifier,
        enabled = enabled,
    )
}

/** FAB para añadir palabras. */
@Composable
fun AddButton(
    text: String,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    ExtendedFloatingActionButton(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        containerColor = colors.primary,
        contentColor = colors.onPrimary,
    ) {
        Icon(painterResource(R.drawable.ic_add), contentDescription = null)
        Spacer(Modifier.width(LocalAppSpacing.current.s))
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/** Botón principal sobre `gameSurface`: igual en los dos temas, como su fondo. */
@Composable
fun PrimaryGameButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BaseButton(
        text = text,
        onClick = onClick,
        colors =
            ButtonDefaults.buttonColors(
                containerColor = LocalAppColors.current.onGameSurface,
                contentColor = MaterialTheme.colorScheme.onPrimaryFixedVariant,
            ),
        modifier = modifier,
    )
}

/** Botón secundario sobre `gameSurface`. */
@Composable
fun SecondaryGameButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val content = LocalAppColors.current.onGameSurface
    BaseButton(
        text = text,
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = Color.Transparent, contentColor = content),
        modifier = modifier,
        border = BorderStroke(1.dp, content),
    )
}

@Composable
private fun filledColors(
    container: Color,
    content: Color,
): ButtonColors {
    val disabled = MaterialTheme.colorScheme.onSurface
    return ButtonDefaults.buttonColors(
        containerColor = container,
        contentColor = content,
        disabledContainerColor = disabled.copy(alpha = DISABLED_CONTAINER_ALPHA),
        disabledContentColor = disabled.copy(alpha = DISABLED_CONTENT_ALPHA),
    )
}

@Composable
private fun BaseButton(
    text: String,
    onClick: () -> Unit,
    colors: ButtonColors,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    border: BorderStroke? = null,
) {
    Button(
        onClick = onClick,
        // Mínimo y no fijo: con la fuente grande, el texto puede ocupar más.
        modifier = modifier.heightIn(min = ButtonHeight),
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        colors = colors,
        elevation = null,
        border = border,
    ) {
        Text(text = text, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge)
    }
}

@ComponentPreviews
@Composable
private fun ButtonsPreview() {
    AppTheme {
        Surface {
            Column(
                modifier = Modifier.padding(LocalAppSpacing.current.l),
                verticalArrangement = Arrangement.spacedBy(LocalAppSpacing.current.s),
            ) {
                PrimaryButton("Guardar", onClick = {})
                PrimaryButton("Guardar", onClick = {}, enabled = false)
                PrimaryButton("Borrar", onClick = {}, isDestructive = true)
                SecondaryButton("Añadir palabras", onClick = {})
                SecondaryButton("Añadir palabras", onClick = {}, enabled = false)
                AppTextButton("Cancelar", onClick = {})
                AppTextButton("Cancelar", onClick = {}, enabled = false)
                AppTextButton("Descartar", onClick = {}, isDestructive = true)
            }
        }
    }
}

@ComponentPreviews
@Composable
private fun GameButtonsPreview() {
    AppTheme {
        Column(
            modifier = Modifier.background(LocalAppColors.current.gameSurface).padding(LocalAppSpacing.current.l),
            verticalArrangement = Arrangement.spacedBy(LocalAppSpacing.current.m),
        ) {
            PrimaryGameButton("Continuar con Google", onClick = {})
            SecondaryGameButton("Entrar como invitado", onClick = {})
        }
    }
}
