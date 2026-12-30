package com.translateme.alvaro.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.R
import com.translateme.alvaro.ui.theme.LocalAppSpacing
import kotlin.math.roundToInt

private val ContentMaxWidth = 600.dp
private val TopBarMinHeight = 64.dp
private val BackButtonMargin = 4.dp

/** Alto de las mayúsculas de Onest, en proporción al tamaño de letra. */
private const val CAP_HEIGHT = 0.707f

/** Lo que ocupa la flecha, a los dos lados para que el título quede en el centro. */
private val TitleMargin = 56.dp

/** Para los elementos de una [SecondaryScreen]: todo el ancho, hasta el máximo. */
val SecondaryContentWidth = Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth()

/**
 * Pantalla secundaria: barra con la flecha para volver y el título centrado, y una lista con scroll.
 *
 * Con [isLoading] no hay lista: con menos elementos perdería la posición guardada al rotar.
 */
@Composable
fun SecondaryScreen(
    title: String,
    onBackClick: () -> Unit,
    snackbarHostState: SnackbarHostState,
    isLoading: Boolean = false,
    content: LazyListScope.() -> Unit,
) {
    val spacing = LocalAppSpacing.current
    val margin = if (LocalAppLayout.current == AppLayout.COMPACT) spacing.l else spacing.xl
    Scaffold(
        modifier = Modifier.semantics { paneTitle = title },
        topBar = { SecondaryTopBar(title, onBackClick) },
        snackbarHost = { AppSnackbarHost(snackbarHostState) },
    ) { padding ->
        if (isLoading) return@Scaffold
        val direction = LocalLayoutDirection.current
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding =
                PaddingValues(
                    start = padding.calculateStartPadding(direction) + margin,
                    top = padding.calculateTopPadding(),
                    end = padding.calculateEndPadding(direction) + margin,
                    bottom = padding.calculateBottomPadding() + spacing.l,
                ),
            verticalArrangement = Arrangement.spacedBy(spacing.s),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            content()
        }
    }
}

/** La barra de Material tiene un alto fijo y cortaría el título con la fuente grande. Esta crece con él. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecondaryTopBar(
    title: String,
    onBackClick: () -> Unit,
) = Surface {
    val titleStyle = MaterialTheme.typography.headlineSmall
    Box(Modifier.windowInsetsPadding(TopAppBarDefaults.windowInsets).fillMaxWidth().heightIn(min = TopBarMinHeight)) {
        BackButton(onBackClick, Modifier.align(Alignment.CenterStart).padding(start = BackButtonMargin))
        Text(
            text = title,
            modifier =
                Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = TitleMargin, vertical = LocalAppSpacing.current.s)
                    .semantics { heading() }
                    .centerCapitals(titleStyle.fontSize),
            textAlign = TextAlign.Center,
            style = titleStyle,
        )
    }
}

@Composable
fun BackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) = IconButton(onClick, modifier) { Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.back)) }

/**
 * Centra las letras, y no su caja: de la primera línea a la última, desde lo alto de las mayúsculas hasta la línea base.
 * La fuente deja más hueco debajo que encima, y junto a un icono el texto se ve alto.
 */
private fun Modifier.centerCapitals(fontSize: TextUnit) =
    layout { measurable, constraints ->
        val text = measurable.measure(constraints)
        val top = text[FirstBaseline] - fontSize.toPx() * CAP_HEIGHT
        val offset = (text.height - top - text[LastBaseline]) / 2
        layout(text.width, text.height) { text.place(0, offset.roundToInt()) }
    }
