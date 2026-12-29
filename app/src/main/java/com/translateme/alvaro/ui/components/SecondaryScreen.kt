package com.translateme.alvaro.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.R
import com.translateme.alvaro.ui.theme.LocalAppSpacing

private val ContentMaxWidth = 600.dp

/** Para los elementos de una [SecondaryScreen]: todo el ancho, hasta el máximo. */
val SecondaryContentWidth = Modifier.widthIn(max = ContentMaxWidth).fillMaxWidth()

/**
 * Pantalla secundaria: flecha para volver, título y una lista con scroll.
 * El título va en la lista y no en la barra, que tiene un alto fijo y lo cortaría con la fuente grande.
 *
 * Con [isLoading] no hay lista, ni siquiera el título: con menos elementos perdería la posición guardada al rotar.
 */
@OptIn(ExperimentalMaterial3Api::class)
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
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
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
            item {
                Text(title, SecondaryContentWidth.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            }
            content()
        }
    }
}
