package com.translateme.alvaro.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.R
import com.translateme.alvaro.ui.theme.AppTheme
import com.translateme.alvaro.ui.theme.LocalAppSpacing
import com.translateme.alvaro.ui.theme.full

private val FieldHeight = 52.dp

/** Campo de una línea con la etiqueta encima. Con [errorMessage], el borde y el texto de debajo pasan a error. */
@Composable
fun AppTextField(
    state: TextFieldState,
    label: String,
    modifier: Modifier = Modifier,
    errorMessage: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    onKeyboardAction: KeyboardActionHandler? = null,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val colors = MaterialTheme.colorScheme
    val spacing = LocalAppSpacing.current
    val isFocused by interactionSource.collectIsFocusedAsState()
    val (borderWidth, borderColor) =
        when {
            errorMessage != null -> 2.dp to colors.error
            isFocused -> 2.dp to colors.primary
            else -> 1.dp to colors.outline
        }
    BasicTextField(
        state = state,
        // Un solo elemento para TalkBack: etiqueta, texto y error.
        modifier = modifier.fillMaxWidth().semantics(mergeDescendants = true) { errorMessage?.let { error(it) } },
        textStyle = MaterialTheme.typography.titleMedium.copy(color = colors.onSurface),
        keyboardOptions = keyboardOptions,
        onKeyboardAction = onKeyboardAction,
        lineLimits = TextFieldLineLimits.SingleLine,
        interactionSource = interactionSource,
        cursorBrush = SolidColor(if (errorMessage != null) colors.error else colors.primary),
        decorator = { innerTextField ->
            Column(verticalArrangement = Arrangement.spacedBy(spacing.xs)) {
                Text(text = label, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                Box(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = FieldHeight)
                            .background(colors.surfaceBright, MaterialTheme.shapes.medium)
                            .border(borderWidth, borderColor, MaterialTheme.shapes.medium)
                            .padding(horizontal = spacing.l, vertical = spacing.m),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    innerTextField()
                }
                if (errorMessage != null) {
                    // TalkBack ya lo lee como el error del campo.
                    Box(Modifier.clearAndSetSemantics {}) {
                        Text(text = errorMessage, color = colors.error, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        },
    )
}

/** Campo de búsqueda. [label] se ve mientras está vacío y es su nombre para TalkBack. */
@Composable
fun SearchField(
    state: TextFieldState,
    label: String,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val spacing = LocalAppSpacing.current
    val textStyle = MaterialTheme.typography.titleMedium
    BasicTextField(
        state = state,
        modifier = modifier.fillMaxWidth().semantics { contentDescription = label },
        textStyle = textStyle.copy(color = colors.onSurface),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        lineLimits = TextFieldLineLimits.SingleLine,
        cursorBrush = SolidColor(colors.primary),
        decorator = { innerTextField ->
            Row(
                modifier =
                    Modifier
                        .heightIn(min = FieldHeight)
                        .background(colors.surfaceContainer, MaterialTheme.shapes.full)
                        .padding(start = spacing.l, end = spacing.xs),
                horizontalArrangement = Arrangement.spacedBy(spacing.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_search), contentDescription = null, tint = colors.onSurfaceVariant)
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (state.text.isEmpty()) {
                        Text(
                            text = label,
                            modifier = Modifier.clearAndSetSemantics {},
                            color = colors.onSurfaceVariant,
                            style = textStyle,
                        )
                    }
                    innerTextField()
                }
                if (state.text.isNotEmpty()) {
                    IconButton(onClick = { state.clearText() }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.clear_search),
                            tint = colors.onSurfaceVariant,
                        )
                    }
                }
            }
        },
    )
}

@ComponentPreviews
@Composable
private fun AppTextFieldPreview() {
    val focused = remember { MutableInteractionSource() }
    AppTheme {
        Surface {
            Column(
                modifier = Modifier.padding(LocalAppSpacing.current.l),
                verticalArrangement = Arrangement.spacedBy(LocalAppSpacing.current.m),
            ) {
                AppTextField(TextFieldState(), label = "Término")
                AppTextField(TextFieldState("Umweg"), label = "Término")
                AppTextField(TextFieldState("Umweg"), label = "Término", interactionSource = focused)
                AppTextField(TextFieldState("Umweg"), label = "Término", errorMessage = "Máximo 30 caracteres")
            }
        }
    }
    // Después de los campos: si se emite antes de que escuchen, se pierde.
    LaunchedEffect(focused) { focused.emit(FocusInteraction.Focus()) }
}

@ComponentPreviews
@Composable
private fun SearchFieldPreview() {
    AppTheme {
        Surface {
            Column(
                modifier = Modifier.padding(LocalAppSpacing.current.l),
                verticalArrangement = Arrangement.spacedBy(LocalAppSpacing.current.m),
            ) {
                SearchField(TextFieldState(), label = "Buscar idioma")
                SearchField(TextFieldState("alemán"), label = "Buscar idioma")
            }
        }
    }
}
