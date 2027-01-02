package com.translateme.alvaro.feature.vocabulary

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxState
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarState
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.translateme.alvaro.R
import com.translateme.alvaro.domain.language.ModelStatus
import com.translateme.alvaro.domain.srs.MasteryLevel
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import com.translateme.alvaro.domain.vocabulary.WordSort
import com.translateme.alvaro.ui.components.AddButton
import com.translateme.alvaro.ui.components.AddButtonHeight
import com.translateme.alvaro.ui.components.AppLayout
import com.translateme.alvaro.ui.components.AppScaffold
import com.translateme.alvaro.ui.components.AppSnackbarHost
import com.translateme.alvaro.ui.components.ComponentPreviews
import com.translateme.alvaro.ui.components.EmptyState
import com.translateme.alvaro.ui.components.FullScreen
import com.translateme.alvaro.ui.components.FullScreenLoading
import com.translateme.alvaro.ui.components.LanguageButton
import com.translateme.alvaro.ui.components.LanguageUi
import com.translateme.alvaro.ui.components.LocalAppLayout
import com.translateme.alvaro.ui.components.MainNavigationArea
import com.translateme.alvaro.ui.components.MasteryFilterChip
import com.translateme.alvaro.ui.components.ScreenPreviews
import com.translateme.alvaro.ui.components.SearchField
import com.translateme.alvaro.ui.components.SecondaryContentWidth
import com.translateme.alvaro.ui.components.WordCard
import com.translateme.alvaro.ui.navigation.VocabularyKey
import com.translateme.alvaro.ui.theme.AppTheme
import com.translateme.alvaro.ui.theme.LocalAppSpacing
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlin.math.roundToInt

/** Lo que baja el icono de Ajustes en la barra de Perfil: los dos quedan a la misma distancia de arriba. */
private val LanguageButtonTopMargin = 20.dp

/** Lo que sobra a cada lado del icono en un botón de 48 dp. */
private val IconButtonInset = 12.dp

/** Cuánto hay que deslizar una palabra para borrarla, respecto a su ancho. */
private const val DELETE_THRESHOLD = 0.4f
private const val ROW_ANIMATION_MILLIS = 250

/**
 * [onEmptyChange] avisa de si el idioma no tiene palabras: con dos paneles, el estado vacío ocupa toda la ventana.
 * [onDeleteWord], de que se borra una palabra, que puede estar abierta al lado.
 */
@Composable
fun VocabularyRoute(
    viewModel: VocabularyViewModel,
    onEmptyChange: (Boolean) -> Unit,
    onLanguageClick: () -> Unit,
    onAddClick: () -> Unit,
    onWordClick: (String) -> Unit,
    onDeleteWord: (String) -> Unit,
    selectedWordId: String?,
    snackbarHostState: SnackbarHostState,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isEmpty = state.content == VocabularyContent.Empty
    LaunchedEffect(isEmpty) { onEmptyChange(isEmpty) }
    val onEvent = { event: VocabularyEvent ->
        if (event is VocabularyEvent.WordSwiped) onDeleteWord(event.id)
        viewModel.onEvent(event)
    }
    VocabularyScreen(
        state,
        viewModel.searchField,
        onEvent,
        onLanguageClick,
        onAddClick,
        onWordClick,
        selectedWordId,
        snackbarHostState,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VocabularyScreen(
    state: VocabularyUiState,
    searchField: TextFieldState,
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
    DeletionSnackbar(state.pendingDeletionCount, onEvent, snackbarHostState)
    BackHandler(enabled = state.showsSearch) { onEvent(VocabularyEvent.SearchClosed) }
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
        topBar = {
            if (state.language != null) {
                val isDownloading = state.modelStatus == ModelStatus.DOWNLOADING
                VocabularyTopBar(state, state.language, searchField, isDownloading, onEvent, onLanguageClick, barState.takeIf { hidesBar })
            }
        },
        snackbarHost = { AppSnackbarHost(snackbarHostState) },
        // Solo al buscar: con el formulario abierto, el teclado es suyo y la lista no se mueve.
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets.run { if (state.showsSearch) union(WindowInsets.ime) else this },
        floatingActionButton = {
            if (state.content != VocabularyContent.Loading) AddButton(stringResource(R.string.vocabulary_add), onAddClick)
        },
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

            VocabularyContent.NoResults -> {
                FullScreen(Modifier.padding(padding)) {
                    EmptyState(
                        icon = R.drawable.ic_search,
                        text = stringResource(R.string.vocabulary_no_results),
                        actionText = stringResource(R.string.vocabulary_clear_filters),
                        onActionClick = { onEvent(VocabularyEvent.ClearFiltersClicked) },
                    )
                }
            }

            is VocabularyContent.Words -> {
                val languageCode = state.language?.code.orEmpty()
                WordList(
                    words = state.content.items,
                    languageCode = languageCode,
                    // Cada idioma, orden, filtro y búsqueda, con su scroll: al cambiar, la lista se ve desde la primera palabra.
                    listState = key(state.listKey(), searchField.text.toString()) { rememberLazyListState() },
                    onWordClick = onWordClick,
                    onWordSwipe = { onEvent(VocabularyEvent.WordSwiped(it)) },
                    hasFailed = state.errorMessage != null,
                    // Fuera de los dos paneles, el formulario tapa la lista.
                    selectedWordId = selectedWordId.takeIf { LocalAppLayout.current == AppLayout.EXPANDED },
                    padding = padding,
                )
            }
        }
    }
}

private val VocabularyUiState.hasWords: Boolean
    get() = content is VocabularyContent.Words || content == VocabularyContent.NoResults

/** Con el vocabulario vacío no se ve, aunque esté abierta: vuelve si se deshace el borrado. */
private val VocabularyUiState.showsSearch: Boolean
    get() = isSearchOpen && hasWords

/** Un texto, para que la posición guardada se recupere en otro proceso: el `hashCode` de un enum cambia. */
private fun VocabularyUiState.listKey() =
    (listOf(language?.code.orEmpty(), sort.name) + levelFilter.sorted().map { it.name }).joinToString()

/** Cada vez que cambia [count] vuelve a salir, con el tiempo desde cero. Si la pantalla se va antes, no confirma nada. */
@Composable
private fun DeletionSnackbar(
    count: Int,
    onEvent: (VocabularyEvent) -> Unit,
    snackbarHostState: SnackbarHostState,
) {
    val message = pluralStringResource(R.plurals.vocabulary_deleted, count, count)
    val undo = stringResource(R.string.undo)
    val currentOnEvent by rememberUpdatedState(onEvent)
    LaunchedEffect(count, snackbarHostState) {
        if (count == 0) return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(message, actionLabel = undo, duration = SnackbarDuration.Long)
        currentOnEvent(
            when (result) {
                SnackbarResult.ActionPerformed -> VocabularyEvent.UndoDeletionClicked
                SnackbarResult.Dismissed -> VocabularyEvent.DeletionSnackbarDismissed
            },
        )
    }
}

/** Sin palabras, solo el idioma. Al buscar, el campo ocupa el sitio del idioma y de los botones. Crece con la fuente, a diferencia de la de Material. Con [hidingState] se esconde lo que él diga. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VocabularyTopBar(
    state: VocabularyUiState,
    language: LanguageUi,
    searchField: TextFieldState,
    isDownloading: Boolean,
    onEvent: (VocabularyEvent) -> Unit,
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
    val hasWords = state.hasWords
    // Solo coge el foco al abrirla, no al girar ni al volver a la pantalla.
    var isFocusPending by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.windowInsetsPadding(TopAppBarDefaults.windowInsets).then(hiding).fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val spacing = LocalAppSpacing.current
        val margin = sideMargin()
        Row(
            modifier =
                Modifier
                    .padding(start = margin, top = LanguageButtonTopMargin, end = margin, bottom = if (hasWords) spacing.xs else spacing.s)
                    .contentWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (state.showsSearch) {
                val focus = remember { FocusRequester() }
                LaunchedEffect(focus) {
                    if (isFocusPending) focus.requestFocus()
                    isFocusPending = false
                }
                SearchField(searchField, stringResource(R.string.vocabulary_search_field), Modifier.focusRequester(focus))
            } else {
                LanguageButton(language, onLanguageClick, Modifier.weight(1f, fill = false), isDownloading)
                if (hasWords) {
                    // El último icono, no su área táctil, queda alineado con las tarjetas.
                    Row(Modifier.offset(x = IconButtonInset)) {
                        SearchButton {
                            isFocusPending = true
                            onEvent(VocabularyEvent.SearchOpened)
                        }
                        SortButton(state.sort, { onEvent(VocabularyEvent.SortSelected(it)) })
                    }
                }
            }
        }
        if (hasWords) LevelFilter(state.levelFilter, onToggle = { onEvent(VocabularyEvent.LevelToggled(it)) })
    }
}

@Composable
private fun SearchButton(onClick: () -> Unit) =
    IconButton(onClick) {
        Icon(painterResource(R.drawable.ic_search), contentDescription = stringResource(R.string.vocabulary_search))
    }

@Composable
private fun SortButton(
    sort: WordSort,
    onSelect: (WordSort) -> Unit,
) = Box {
    var isOpen by rememberSaveable { mutableStateOf(false) }
    IconButton(onClick = { isOpen = true }) {
        Icon(painterResource(R.drawable.ic_sort), contentDescription = stringResource(R.string.vocabulary_sort))
    }
    DropdownMenu(
        expanded = isOpen,
        onDismissRequest = { isOpen = false },
        shape = MaterialTheme.shapes.medium,
        containerColor = MaterialTheme.colorScheme.surfaceBright,
    ) {
        SortMenuItems(sort) {
            isOpen = false
            onSelect(it)
        }
    }
}

@Composable
private fun SortMenuItems(
    selected: WordSort,
    onSelect: (WordSort) -> Unit,
) = WordSort.entries.forEach { sort ->
    val check: @Composable () -> Unit = { Icon(painterResource(R.drawable.ic_check), contentDescription = null) }
    DropdownMenuItem(
        text = { Text(stringResource(sort.label), style = MaterialTheme.typography.bodyLarge) },
        onClick = { onSelect(sort) },
        modifier = Modifier.semantics { this.selected = sort == selected },
        trailingIcon = check.takeIf { sort == selected },
    )
}

@get:StringRes
private val WordSort.label: Int
    get() =
        when (this) {
            WordSort.RECENT -> R.string.word_sort_recent
            WordSort.ALPHABETICAL -> R.string.word_sort_alphabetical
            WordSort.NEXT_REVIEW -> R.string.word_sort_next_review
            WordSort.MOST_FAILED -> R.string.word_sort_most_failed
        }

@Composable
private fun LevelFilter(
    selected: ImmutableSet<MasteryLevel>,
    onToggle: (MasteryLevel) -> Unit,
) {
    val scroll = rememberScrollState()
    val margin = Modifier.padding(horizontal = sideMargin())
    Row(
        // En el móvil los chips llegan hasta el borde de la pantalla al deslizarlos; en el resto, hasta el de la lista.
        modifier =
            if (LocalAppLayout.current == AppLayout.COMPACT) {
                Modifier.fillMaxWidth().horizontalScroll(scroll).then(margin)
            } else {
                margin.contentWidth().horizontalScroll(scroll)
            },
        horizontalArrangement = Arrangement.spacedBy(LocalAppSpacing.current.s),
    ) {
        MasteryLevel.entries.forEach { MasteryFilterChip(it, selected = it in selected, onClick = { onToggle(it) }) }
    }
}

@Composable
private fun WordList(
    words: ImmutableList<WordItemUi>,
    languageCode: String,
    listState: LazyListState,
    onWordClick: (String) -> Unit,
    onWordSwipe: (String) -> Unit,
    hasFailed: Boolean,
    selectedWordId: String?,
    padding: PaddingValues,
) {
    val spacing = LocalAppSpacing.current
    val direction = LocalLayoutDirection.current
    val margin = sideMargin()
    val width = Modifier.contentWidth()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        state = listState,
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
            val animation = tween<Float>(ROW_ANIMATION_MILLIS)
            SwipeToDelete(
                onDelete = { onWordSwipe(word.id) },
                hasFailed = hasFailed,
                modifier = Modifier.animateItem(animation, tween(ROW_ANIMATION_MILLIS), animation).then(width),
            ) { deleteAction ->
                WordCard(
                    term = word.term,
                    translation = word.translation,
                    partOfSpeech = word.partOfSpeech,
                    masteryLevel = word.masteryLevel,
                    languageCode = languageCode,
                    onClick = { onWordClick(word.id) },
                    modifier = deleteAction.fillMaxWidth(),
                    isSelected = word.id == selectedWordId,
                )
            }
        }
    }
}

/**
 * Se borra al deslizar hacia el principio. [content] recibe el modificador con la misma acción para TalkBack. Con
 * [hasFailed] vuelve a su sitio.
 */
@Composable
private fun SwipeToDelete(
    onDelete: () -> Unit,
    hasFailed: Boolean,
    modifier: Modifier,
    content: @Composable (deleteAction: Modifier) -> Unit,
) {
    // Sin guardarlo: la palabra que vuelve al deshacer seguiría deslizada, fuera de la vista.
    val state = remember { SwipeToDismissBoxState(SwipeToDismissBoxValue.Settled) { it * DELETE_THRESHOLD } }
    LaunchedEffect(hasFailed) { if (hasFailed) state.reset() }
    val label = stringResource(R.string.delete)
    SwipeToDismissBox(
        state = state,
        // En reposo no se dibuja: asomaría por las esquinas de la tarjeta.
        backgroundContent = { if (state.dismissDirection != SwipeToDismissBoxValue.Settled) DeleteBackground() },
        modifier = modifier,
        enableDismissFromStartToEnd = false,
        onDismiss = { onDelete() },
    ) {
        content(
            Modifier.semantics {
                customActions =
                    listOf(
                        CustomAccessibilityAction(label) {
                            onDelete()
                            true
                        },
                    )
            },
        )
    }
}

@Composable
private fun DeleteBackground() =
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.error, MaterialTheme.shapes.medium)
                .padding(horizontal = LocalAppSpacing.current.l),
        contentAlignment = Alignment.CenterEnd,
    ) {
        Icon(painterResource(R.drawable.ic_delete), contentDescription = null, tint = MaterialTheme.colorScheme.onError)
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

@ScreenPreviews
@Composable
private fun FilteredVocabularyScreenPreview() =
    Preview(
        content = VocabularyContent.Words(previewWords.filter { it.masteryLevel <= MasteryLevel.LEARNING }.toImmutableList()),
        levelFilter = persistentSetOf(MasteryLevel.NEW, MasteryLevel.LEARNING),
    )

@ScreenPreviews
@Composable
private fun NoResultsVocabularyScreenPreview() = Preview(VocabularyContent.NoResults, levelFilter = persistentSetOf(MasteryLevel.MASTERED))

@ScreenPreviews
@Composable
private fun SearchVocabularyScreenPreview() =
    Preview(VocabularyContent.Words(previewWords.filter { it.term == "übersetzen" }.toImmutableList()), query = "ubers")

@ScreenPreviews
@Composable
private fun NoResultsSearchVocabularyScreenPreview() = Preview(VocabularyContent.NoResults, query = "haus")

/** Lo de dentro del menú. */
@ComponentPreviews
@Composable
private fun SortMenuPreview() =
    AppTheme {
        Surface(color = MaterialTheme.colorScheme.surfaceBright) {
            Column(Modifier.width(IntrinsicSize.Max)) { SortMenuItems(WordSort.RECENT, onSelect = {}) }
        }
    }

@ScreenPreviews
@Composable
private fun DeletedWordsVocabularyScreenPreview() = Preview(VocabularyContent.Words(previewWords), pendingDeletionCount = 2)

/** A medio deslizar. */
@ComponentPreviews
@Composable
private fun SwipedWordPreview() =
    AppTheme {
        Surface {
            Box(Modifier.padding(LocalAppSpacing.current.l).height(IntrinsicSize.Min)) {
                DeleteBackground()
                WordCard(
                    term = "Umweg",
                    translation = "rodeo",
                    partOfSpeech = PartOfSpeech.NOUN,
                    masteryLevel = MasteryLevel.REVIEW,
                    languageCode = "de",
                    onClick = {},
                    modifier = Modifier.offset(x = (-80).dp),
                )
            }
        }
    }

@Composable
private fun Preview(
    content: VocabularyContent,
    levelFilter: ImmutableSet<MasteryLevel> = persistentSetOf(),
    pendingDeletionCount: Int = 0,
    query: String? = null,
) = AppTheme {
    AppScaffold(selected = VocabularyKey, isNavigationVisible = true, onSelect = {}) {
        MainNavigationArea {
            VocabularyScreen(
                state =
                    VocabularyUiState(
                        LanguageUi("de", "Alemán"),
                        content,
                        levelFilter = levelFilter,
                        isSearchOpen = query != null,
                        pendingDeletionCount = pendingDeletionCount,
                    ),
                searchField = remember { TextFieldState(query.orEmpty()) },
                onEvent = {},
                onLanguageClick = {},
                onAddClick = {},
                onWordClick = {},
                selectedWordId = null,
                snackbarHostState = remember { SnackbarHostState() },
            )
        }
    }
}
