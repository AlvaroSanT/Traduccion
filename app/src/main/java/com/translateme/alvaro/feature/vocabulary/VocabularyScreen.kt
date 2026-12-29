package com.translateme.alvaro.feature.vocabulary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarState
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.translateme.alvaro.R
import com.translateme.alvaro.domain.srs.MasteryLevel
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import com.translateme.alvaro.ui.components.AppLayout
import com.translateme.alvaro.ui.components.AppScaffold
import com.translateme.alvaro.ui.components.AppSnackbarHost
import com.translateme.alvaro.ui.components.EmptyState
import com.translateme.alvaro.ui.components.FullScreen
import com.translateme.alvaro.ui.components.FullScreenLoading
import com.translateme.alvaro.ui.components.LanguageButton
import com.translateme.alvaro.ui.components.LanguageUi
import com.translateme.alvaro.ui.components.LocalAppLayout
import com.translateme.alvaro.ui.components.ScreenPreviews
import com.translateme.alvaro.ui.components.SecondaryContentWidth
import com.translateme.alvaro.ui.components.WordCard
import com.translateme.alvaro.ui.navigation.VocabularyKey
import com.translateme.alvaro.ui.theme.AppTheme
import com.translateme.alvaro.ui.theme.LocalAppSpacing
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlin.math.roundToInt

private val AddButtonHeight = 56.dp

/** Lo que baja el icono de Ajustes en la barra de Perfil: los dos quedan a la misma distancia de arriba. */
private val LanguageButtonTopMargin = 20.dp

/** [onEmptyChange] avisa de si el idioma no tiene palabras: con dos paneles, el estado vacío ocupa toda la ventana. */
@Composable
fun VocabularyRoute(
    viewModel: VocabularyViewModel,
    onEmptyChange: (Boolean) -> Unit,
    onLanguageClick: () -> Unit,
    onAddClick: () -> Unit,
    onWordClick: (String) -> Unit,
    selectedWordId: String?,
    snackbarHostState: SnackbarHostState,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isEmpty = state.content == VocabularyContent.Empty
    LaunchedEffect(isEmpty) { onEmptyChange(isEmpty) }
    VocabularyScreen(state, viewModel::onEvent, onLanguageClick, onAddClick, onWordClick, selectedWordId, snackbarHostState)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VocabularyScreen(
    state: VocabularyUiState,
    onEvent: (VocabularyEvent) -> Unit,
    onLanguageClick: () -> Unit,
    onAddClick: () -> Unit,
    onWordClick: (String) -> Unit,
    selectedWordId: String?,
    snackbarHostState: SnackbarHostState,
) {
    val errorText = stringResource(R.string.message_unexpected_error)
    LaunchedEffect(state.errorMessage, errorText) {
        if (state.errorMessage != null) {
            snackbarHostState.showSnackbar(errorText)
            onEvent(VocabularyEvent.ErrorConsumed)
        }
    }
    val name = stringResource(R.string.destination_vocabulary)
    val barState = rememberTopAppBarState()
    val scrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(barState)
    // Con poco alto, la barra deja sitio a la lista al bajar. Sin lista que recorrer, se queda.
    val hidesBar = LocalAppLayout.current == AppLayout.SHORT && state.content is VocabularyContent.Words
    Scaffold(
        modifier =
            Modifier
                .semantics { paneTitle = name }
                .then(if (hidesBar) Modifier.nestedScroll(scrollBehavior.nestedScrollConnection) else Modifier),
        topBar = { if (state.language != null) VocabularyTopBar(state.language, onLanguageClick, barState.takeIf { hidesBar }) },
        snackbarHost = { AppSnackbarHost(snackbarHostState) },
        floatingActionButton = { if (state.content != VocabularyContent.Loading) AddButton(onAddClick) },
    ) { padding ->
        when (state.content) {
            VocabularyContent.Loading -> {
                FullScreenLoading(Modifier.padding(padding))
            }

            VocabularyContent.Empty -> {
                FullScreen(Modifier.padding(padding)) {
                    // Deja debajo el mismo hueco que ocupa la barra, y reserva dos líneas aunque el idioma sea corto:
                    // así queda a la misma altura que en Inicio y Perfil.
                    val statusBar = ScaffoldDefaults.contentWindowInsets.asPaddingValues().calculateTopPadding()
                    EmptyState(
                        icon = R.drawable.ic_menu_book,
                        text = stringResource(R.string.vocabulary_empty, state.language?.displayName.orEmpty()),
                        modifier = Modifier.padding(bottom = (padding.calculateTopPadding() - statusBar).coerceAtLeast(0.dp)),
                        minTextLines = 2,
                    )
                }
            }

            is VocabularyContent.Words -> {
                WordList(
                    words = state.content.items,
                    languageCode = state.language?.code.orEmpty(),
                    onWordClick = onWordClick,
                    // Fuera de los dos paneles, el formulario tapa la lista.
                    selectedWordId = selectedWordId.takeIf { LocalAppLayout.current == AppLayout.EXPANDED },
                    padding = padding,
                )
            }
        }
    }
}

/** Crece con la fuente, a diferencia de la de Material. Con [hidingState] se esconde lo que él diga. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VocabularyTopBar(
    language: LanguageUi,
    onLanguageClick: () -> Unit,
    hidingState: TopAppBarState?,
) = Surface(Modifier.fillMaxWidth()) {
    val hiding =
        if (hidingState == null) {
            Modifier
        } else {
            Modifier
                .clipToBounds()
                .layout { measurable, constraints ->
                    val bar = measurable.measure(constraints)
                    val offset = hidingState.heightOffset.roundToInt().coerceIn(-bar.height, 0)
                    layout(bar.width, bar.height + offset) { bar.place(0, offset) }
                }.onSizeChanged { hidingState.heightOffsetLimit = -it.height.toFloat() }
        }
    Box(Modifier.windowInsetsPadding(TopAppBarDefaults.windowInsets).then(hiding).fillMaxWidth(), Alignment.Center) {
        val margin = sideMargin()
        Box(
            Modifier
                .padding(start = margin, top = LanguageButtonTopMargin, end = margin, bottom = LocalAppSpacing.current.s)
                .contentWidth(),
        ) {
            LanguageButton(language, onLanguageClick)
        }
    }
}

@Composable
private fun WordList(
    words: ImmutableList<WordItemUi>,
    languageCode: String,
    onWordClick: (String) -> Unit,
    selectedWordId: String?,
    padding: PaddingValues,
) {
    val spacing = LocalAppSpacing.current
    val direction = LocalLayoutDirection.current
    val margin = sideMargin()
    val width = Modifier.contentWidth()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding =
            PaddingValues(
                start = padding.calculateStartPadding(direction) + margin,
                top = padding.calculateTopPadding(),
                end = padding.calculateEndPadding(direction) + margin,
                // Para que "Añadir" no tape la última palabra.
                bottom = padding.calculateBottomPadding() + AddButtonHeight + spacing.l * 2,
            ),
        verticalArrangement = Arrangement.spacedBy(spacing.s),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item {
            Text(
                text = pluralStringResource(R.plurals.word_count, words.size, words.size),
                modifier = width,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        items(words, key = { it.id }) { word ->
            WordCard(
                term = word.term,
                translation = word.translation,
                partOfSpeech = word.partOfSpeech,
                masteryLevel = word.masteryLevel,
                languageCode = languageCode,
                onClick = { onWordClick(word.id) },
                modifier = width,
                isSelected = word.id == selectedWordId,
            )
        }
    }
}

@Composable
private fun AddButton(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    ExtendedFloatingActionButton(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        containerColor = colors.primary,
        contentColor = colors.onPrimary,
    ) {
        Icon(painterResource(R.drawable.ic_add), contentDescription = null)
        Spacer(Modifier.width(LocalAppSpacing.current.s))
        Text(stringResource(R.string.vocabulary_add), style = MaterialTheme.typography.labelLarge)
    }
}

/** En `EXPANDED` la lista ya es un panel estrecho y lo ocupa entero. */
@Composable
private fun Modifier.contentWidth(): Modifier =
    then(if (LocalAppLayout.current == AppLayout.EXPANDED) Modifier.fillMaxWidth() else SecondaryContentWidth)

@Composable
private fun sideMargin(): Dp = LocalAppSpacing.current.run { if (LocalAppLayout.current == AppLayout.COMPACT) l else xl }

private val previewWords =
    persistentListOf(
        WordItemUi("1", "Umweg", "rodeo", PartOfSpeech.NOUN, MasteryLevel.NEW),
        WordItemUi("2", "übersetzen", "traducir", PartOfSpeech.VERB, MasteryLevel.LEARNING),
        WordItemUi("3", "doch", "sí", partOfSpeech = null, MasteryLevel.REVIEW),
        WordItemUi("4", "gemütlich", "acogedor", PartOfSpeech.ADJECTIVE, MasteryLevel.MASTERED),
        WordItemUi("5", "sich auseinandersetzen mit etw", "enfrentarse a algo complicado", PartOfSpeech.VERB, MasteryLevel.REVIEW),
        WordItemUi("6", "trotzdem", "aun así", PartOfSpeech.ADVERB, MasteryLevel.LEARNING),
    )

@ScreenPreviews
@Composable
private fun VocabularyScreenPreview() = Preview(VocabularyContent.Words(previewWords))

@ScreenPreviews
@Composable
private fun EmptyVocabularyScreenPreview() = Preview(VocabularyContent.Empty)

@Composable
private fun Preview(content: VocabularyContent) =
    AppTheme {
        AppScaffold(selected = VocabularyKey, isNavigationVisible = true, onSelect = {}) {
            VocabularyScreen(
                state = VocabularyUiState(LanguageUi("de", "Alemán"), content),
                onEvent = {},
                onLanguageClick = {},
                onAddClick = {},
                onWordClick = {},
                selectedWordId = null,
                snackbarHostState = remember { SnackbarHostState() },
            )
        }
    }
