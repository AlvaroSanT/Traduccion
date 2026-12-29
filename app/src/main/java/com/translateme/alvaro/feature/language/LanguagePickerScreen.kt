package com.translateme.alvaro.feature.language

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.translateme.alvaro.R
import com.translateme.alvaro.ui.components.AppLayout
import com.translateme.alvaro.ui.components.AppSnackbarHost
import com.translateme.alvaro.ui.components.LanguageRow
import com.translateme.alvaro.ui.components.LanguageUi
import com.translateme.alvaro.ui.components.LocalAppLayout
import com.translateme.alvaro.ui.components.ProvideAppLayout
import com.translateme.alvaro.ui.components.ScreenPreviews
import com.translateme.alvaro.ui.components.SearchField
import com.translateme.alvaro.ui.components.SecondaryContentWidth
import com.translateme.alvaro.ui.theme.AppTheme
import com.translateme.alvaro.ui.theme.LocalAppSpacing
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.drop

@Composable
fun LanguagePickerRoute(viewModel: LanguagePickerViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    LanguagePickerScreen(state, viewModel.searchField, viewModel::onEvent)
}

@Composable
fun LanguagePickerScreen(
    state: LanguagePickerUiState,
    searchField: TextFieldState,
    onEvent: (LanguagePickerEvent) -> Unit,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val errorMessage = stringResource(R.string.message_unexpected_error)
    LaunchedEffect(state.showUnexpectedError, errorMessage) {
        if (state.showUnexpectedError) {
            snackbarHostState.showSnackbar(errorMessage)
            onEvent(LanguagePickerEvent.UnexpectedErrorConsumed)
        }
    }
    val title = stringResource(R.string.language_picker_title)
    Scaffold(
        modifier = Modifier.semantics { paneTitle = title },
        snackbarHost = { AppSnackbarHost(snackbarHostState) },
        // Con el teclado: si no, taparía los últimos idiomas.
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        LanguageList(state, title, searchField, onEvent, Modifier.padding(padding))
    }
}

/**
 * La búsqueda se queda fija arriba. En `SHORT`, el título va a su lado; en el resto se va con el scroll, para
 * que con la fuente grande o el teclado abierto quede sitio para los idiomas.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LanguageList(
    state: LanguagePickerUiState,
    title: String,
    searchField: TextFieldState,
    onEvent: (LanguagePickerEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalAppSpacing.current
    val layout = LocalAppLayout.current
    val isShort = layout == AppLayout.SHORT
    val searchIndex = if (isShort) 0 else 1
    val listState = rememberLazyListState()
    LaunchedEffect(searchField, searchIndex) {
        // Al cambiar la búsqueda, los resultados se ven desde el primero.
        snapshotFlow { searchField.text.toString() }.drop(1).collect {
            if (listState.firstVisibleItemIndex > searchIndex) listState.scrollToItem(searchIndex)
        }
    }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = listState,
        contentPadding =
            PaddingValues(
                start = if (layout == AppLayout.COMPACT) spacing.l else spacing.xl,
                end = if (layout == AppLayout.COMPACT) spacing.l else spacing.xl,
                bottom = spacing.l,
            ),
        verticalArrangement = Arrangement.spacedBy(spacing.s),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (!isShort) {
            item { Title(title, MaterialTheme.typography.headlineMedium, SecondaryContentWidth.padding(top = spacing.xl)) }
        }
        stickyHeader {
            // Los idiomas pasan por debajo.
            Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface), Alignment.Center) {
                Row(
                    modifier = SecondaryContentWidth.padding(vertical = spacing.s),
                    horizontalArrangement = Arrangement.spacedBy(spacing.l),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isShort) Title(title, MaterialTheme.typography.headlineSmall, Modifier.weight(1f))
                    SearchField(searchField, stringResource(R.string.language_picker_search), Modifier.weight(1f))
                }
            }
        }
        if (state.hasNoResults) {
            item { NoResults(searchField.text.trim().toString()) }
        } else {
            item { SectionTitle(stringResource(R.string.language_picker_all)) }
            items(state.allLanguages) { language ->
                LanguageRow(language, { onEvent(LanguagePickerEvent.LanguageSelected(language.code)) }, SecondaryContentWidth)
            }
        }
    }
}

@Composable
private fun Title(
    text: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
) = Text(text, modifier.semantics { heading() }, style = style)

@Composable
private fun SectionTitle(text: String) =
    Text(text, SecondaryContentWidth.semantics { heading() }, style = MaterialTheme.typography.titleSmall)

@Composable
private fun NoResults(query: String) =
    Text(
        text = stringResource(R.string.language_picker_no_results, query),
        modifier = SecondaryContentWidth.padding(top = LocalAppSpacing.current.l),
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyLarge,
    )

private val previewLanguages =
    listOf("af" to "Afrikáans", "sq" to "Albanés", "de" to "Alemán", "ar" to "Árabe", "bn" to "Bengalí", "be" to "Bielorruso")
        .map { (code, name) -> LanguageUi(code, name) }
        .toImmutableList()

@ScreenPreviews
@Composable
private fun LanguagePickerScreenPreview() =
    AppTheme {
        ProvideAppLayout { LanguagePickerScreen(LanguagePickerUiState(previewLanguages), remember { TextFieldState() }, onEvent = {}) }
    }

@ScreenPreviews
@Composable
private fun NoResultsLanguagePickerScreenPreview() =
    AppTheme {
        ProvideAppLayout {
            LanguagePickerScreen(LanguagePickerUiState(hasNoResults = true), remember { TextFieldState("klingon") }, onEvent = {})
        }
    }
