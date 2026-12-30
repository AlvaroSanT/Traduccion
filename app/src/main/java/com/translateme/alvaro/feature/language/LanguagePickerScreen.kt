package com.translateme.alvaro.feature.language

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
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
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.translateme.alvaro.R
import com.translateme.alvaro.domain.language.ModelStatus
import com.translateme.alvaro.ui.components.AppLayout
import com.translateme.alvaro.ui.components.AppSnackbarHost
import com.translateme.alvaro.ui.components.BackButton
import com.translateme.alvaro.ui.components.LanguageRow
import com.translateme.alvaro.ui.components.LanguageUi
import com.translateme.alvaro.ui.components.LocalAppLayout
import com.translateme.alvaro.ui.components.ProvideAppLayout
import com.translateme.alvaro.ui.components.ScreenPreviews
import com.translateme.alvaro.ui.components.SearchField
import com.translateme.alvaro.ui.components.SecondaryContentWidth
import com.translateme.alvaro.ui.components.SecondaryTopBar
import com.translateme.alvaro.ui.theme.AppTheme
import com.translateme.alvaro.ui.theme.LocalAppSpacing
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.drop

@Composable
fun LanguagePickerRoute(
    viewModel: LanguagePickerViewModel,
    onBackClick: () -> Unit,
    onFinished: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnFinished by rememberUpdatedState(onFinished)
    LaunchedEffect(state.isFinished) {
        if (state.isFinished) {
            currentOnFinished()
            viewModel.onEvent(LanguagePickerEvent.FinishConsumed)
        }
    }
    LanguagePickerScreen(state, viewModel.searchField, viewModel::onEvent, onBackClick, snackbarHostState)
}

/** La primera vez no hay flecha, así que [onBackClick] no se usa. */
@Composable
fun LanguagePickerScreen(
    state: LanguagePickerUiState,
    searchField: TextFieldState,
    onEvent: (LanguagePickerEvent) -> Unit,
    onBackClick: () -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val errorMessage = stringResource(R.string.message_unexpected_error)
    LaunchedEffect(state.showUnexpectedError, errorMessage) {
        if (state.showUnexpectedError) {
            snackbarHostState.showSnackbar(errorMessage)
            onEvent(LanguagePickerEvent.UnexpectedErrorConsumed)
        }
    }
    val title = stringResource(if (state.isFirstTime) R.string.language_picker_title else R.string.language_picker_change_title)
    Scaffold(
        modifier = Modifier.semantics { paneTitle = title },
        snackbarHost = { AppSnackbarHost(snackbarHostState) },
        // Con el teclado: si no, taparía los últimos idiomas.
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        LanguageList(state, title, searchField, onEvent, onBackClick, Modifier.padding(padding).consumeWindowInsets(padding))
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
    onBackClick: () -> Unit,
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
    // La barra con la flecha ocupa todo el ancho, así que el margen lo pone cada elemento.
    val width = Modifier.padding(horizontal = if (layout == AppLayout.COMPACT) spacing.l else spacing.xl).then(SecondaryContentWidth)
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        state = listState,
        contentPadding = PaddingValues(bottom = spacing.l),
        verticalArrangement = Arrangement.spacedBy(spacing.s),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (!isShort) {
            item {
                if (state.isFirstTime) {
                    Title(title, MaterialTheme.typography.headlineMedium, width.padding(top = spacing.xl))
                } else {
                    SecondaryTopBar(title, onBackClick)
                }
            }
        }
        stickyHeader {
            // Los idiomas pasan por debajo.
            Box(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface), Alignment.Center) {
                Row(
                    modifier = width.padding(vertical = spacing.s),
                    horizontalArrangement = Arrangement.spacedBy(spacing.l),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (isShort && !state.isFirstTime) BackButton(onBackClick)
                    if (isShort) Title(title, MaterialTheme.typography.headlineSmall, Modifier.weight(1f))
                    SearchField(searchField, stringResource(R.string.language_picker_search), Modifier.weight(1f))
                }
            }
        }
        if (state.hasNoResults) {
            item { NoResults(searchField.text.trim().toString(), width) }
        }
        if (state.myLanguages.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.language_picker_mine), width) }
            items(state.myLanguages) { (language, wordCount, isActive, modelStatus) ->
                LanguageRow(
                    language = language,
                    onClick = { onEvent(LanguagePickerEvent.LanguageSelected(language.code)) },
                    modifier = width,
                    wordCount = wordCount,
                    isActive = isActive,
                    modelStatus = modelStatus,
                    onRetryClick = { onEvent(LanguagePickerEvent.RetryDownloadClicked(language.code)) },
                )
            }
        }
        if (state.allLanguages.isNotEmpty()) {
            val top = if (state.myLanguages.isEmpty()) 0.dp else spacing.l
            item { SectionTitle(stringResource(R.string.language_picker_all), width.padding(top = top)) }
            items(state.allLanguages) { language ->
                LanguageRow(language, { onEvent(LanguagePickerEvent.LanguageSelected(language.code)) }, width)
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
private fun SectionTitle(
    text: String,
    modifier: Modifier,
) = Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)

@Composable
private fun NoResults(
    query: String,
    modifier: Modifier,
) = Text(
    text = stringResource(R.string.language_picker_no_results, query),
    modifier = modifier.padding(top = LocalAppSpacing.current.l),
    textAlign = TextAlign.Center,
    style = MaterialTheme.typography.bodyLarge,
)

private val previewLanguages =
    listOf("af" to "Afrikáans", "sq" to "Albanés", "de" to "Alemán", "ar" to "Árabe", "bn" to "Bengalí", "be" to "Bielorruso")
        .map { (code, name) -> LanguageUi(code, name) }
        .toImmutableList()

@ScreenPreviews
@Composable
private fun LanguagePickerScreenPreview() = Preview(LanguagePickerUiState(isFirstTime = true, allLanguages = previewLanguages))

@ScreenPreviews
@Composable
private fun ChangeLanguagePickerScreenPreview() =
    Preview(
        LanguagePickerUiState(
            isFirstTime = false,
            myLanguages =
                persistentListOf(
                    StudyLanguageUi(LanguageUi("de", "Alemán"), wordCount = 128, isActive = true, ModelStatus.DOWNLOADING),
                    StudyLanguageUi(LanguageUi("fr", "Francés"), wordCount = 1, isActive = false, ModelStatus.FAILED),
                ),
            allLanguages = previewLanguages.filter { it.code != "de" }.toImmutableList(),
        ),
    )

@ScreenPreviews
@Composable
private fun NoResultsLanguagePickerScreenPreview() =
    Preview(LanguagePickerUiState(isFirstTime = true, hasNoResults = true), query = "klingon")

@Composable
private fun Preview(
    state: LanguagePickerUiState,
    query: String = "",
) = AppTheme {
    ProvideAppLayout { LanguagePickerScreen(state, remember { TextFieldState(query) }, onEvent = {}, onBackClick = {}) }
}
