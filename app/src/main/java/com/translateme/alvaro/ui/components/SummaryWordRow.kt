package com.translateme.alvaro.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.R
import com.translateme.alvaro.ui.theme.AppTheme
import com.translateme.alvaro.ui.theme.LocalAppColors
import com.translateme.alvaro.ui.theme.LocalAppSpacing

private val RowMinHeight = 56.dp
private val RowHorizontalPadding = 14.dp

/**
 * Una palabra del resumen, acertada o fallada. [languageCode] es el idioma del término: TalkBack lo lee en él. [trailing]
 * es el hueco para una acción.
 */
@Composable
fun SummaryWordRow(
    term: String,
    translation: String,
    languageCode: String,
    isCorrect: Boolean,
    modifier: Modifier = Modifier,
    trailing: @Composable (() -> Unit)? = null,
) {
    val spacing = LocalAppSpacing.current
    val colors = MaterialTheme.colorScheme
    Surface(modifier, MaterialTheme.shapes.medium, colors.surfaceBright, colors.onSurface) {
        Row(
            modifier =
                Modifier.fillMaxWidth().heightIn(min = RowMinHeight).padding(horizontal = RowHorizontalPadding, vertical = spacing.s),
            horizontalArrangement = Arrangement.spacedBy(spacing.m),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // La acción queda fuera, para que TalkBack pueda llegar a ella.
            Row(
                modifier = Modifier.weight(1f).semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.spacedBy(spacing.m),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ResultIcon(isCorrect)
                Column {
                    Text(
                        text = AnnotatedString(term, SpanStyle(localeList = LocaleList(languageCode))),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(translation, color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                }
            }
            trailing?.invoke()
        }
    }
}

/** No dice nada con TalkBack: el resultado ya está en el título de la sección. */
@Composable
private fun ResultIcon(isCorrect: Boolean) {
    val colors = MaterialTheme.colorScheme
    val appColors = LocalAppColors.current
    Box(
        modifier =
            Modifier
                .size(32.dp)
                .background(if (isCorrect) appColors.successContainer else colors.errorContainer, MaterialTheme.shapes.extraSmall),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(if (isCorrect) R.drawable.ic_check else R.drawable.ic_close),
            contentDescription = null,
            tint = if (isCorrect) appColors.onSuccessContainer else colors.onErrorContainer,
        )
    }
}

@ComponentPreviews
@Composable
private fun SummaryWordRowPreview() {
    AppTheme {
        Surface {
            Column(
                modifier = Modifier.padding(LocalAppSpacing.current.l),
                verticalArrangement = Arrangement.spacedBy(LocalAppSpacing.current.s),
            ) {
                SummaryWordRow("Umweg", "rodeo", languageCode = "de", isCorrect = false)
                SummaryWordRow("Brücke", "puente", languageCode = "de", isCorrect = true)
                SummaryWordRow("Geschwindigkeitsgrenze", "límite de velocidad", languageCode = "de", isCorrect = true)
            }
        }
    }
}
