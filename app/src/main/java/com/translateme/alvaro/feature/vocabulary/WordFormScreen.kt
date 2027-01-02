package com.translateme.alvaro.feature.vocabulary

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.KeyboardActionHandler
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.translateme.alvaro.R
import com.translateme.alvaro.domain.translation.TranslationCandidate
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import com.translateme.alvaro.domain.vocabulary.WordRules
import com.translateme.alvaro.ui.components.AppLayout
import com.translateme.alvaro.ui.components.AppTextField
import com.translateme.alvaro.ui.components.CandidateList
import com.translateme.alvaro.ui.components.ConfirmDialog
import com.translateme.alvaro.ui.components.DialogAction
import com.translateme.alvaro.ui.components.LocalAppLayout
import com.translateme.alvaro.ui.components.PartOfSpeechChip
import com.translateme.alvaro.ui.components.PrimaryButton
import com.translateme.alvaro.ui.components.ProvideAppLayout
import com.translateme.alvaro.ui.components.ScreenPreviews
import com.translateme.alvaro.ui.navigation.OnCloseRequest
import com.translateme.alvaro.ui.navigation.TopLevelKey
import com.translateme.alvaro.ui.theme.AppTheme
import com.translateme.alvaro.ui.theme.LocalAppSpacing
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.flow.first

private const val SUGGESTIONS_ANIMATION_MILLIS = 250

@Composable
fun WordFormRoute(
    viewModel: WordFormViewModel,
    requests: WordFormRequests,
    onClose: () -> Unit,
    onOpenWord: (String?) -> Unit,
    onLeave: (TopLevelKey) -> Unit,
    onChangeLanguage: () -> Unit,
    onWordDeleted: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnClose by rememberUpdatedState(onClose)
    val currentOnOpenWord by rememberUpdatedState(onOpenWord)
    val currentOnLeave by rememberUpdatedState(onLeave)
    val currentOnChangeLanguage by rememberUpdatedState(onChangeLanguage)
    val currentOnWordDeleted by rememberUpdatedState(onWordDeleted)
    OnCloseRequest { viewModel.onEvent(WordFormEvent.CloseRequested) }
    requests.Handle(remember(viewModel) { { viewModel.onEvent(it) } })
    LaunchedEffect(viewModel, state.result) {
        when (val result = state.result) {
            WordFormResult.Close -> {
                currentOnClose()
                viewModel.onEvent(WordFormEvent.ResultConsumed)
            }

            WordFormResult.WordDeleted -> {
                currentOnClose()
                currentOnWordDeleted()
                viewModel.onEvent(WordFormEvent.ResultConsumed)
            }

            is WordFormResult.OpenWord -> {
                currentOnOpenWord(result.id)
                viewModel.onEvent(WordFormEvent.ResultConsumed)
            }

            is WordFormResult.Leave -> {
                currentOnLeave(result.destination)
                viewModel.onEvent(WordFormEvent.ResultConsumed)
            }

            WordFormResult.ChangeLanguage -> {
                currentOnChangeLanguage()
                viewModel.onEvent(WordFormEvent.ResultConsumed)
            }

            null -> {}
        }
    }
    WordFormContent(state, viewModel.termField, viewModel.translationField, viewModel::onEvent)
}

/** El formulario sin contenedor: no sabe si está en un sheet o en un panel. "Guardar" no se va con el scroll. */
@Composable
fun WordFormContent(
    state: WordFormUiState,
    termField: TextFieldState,
    translationField: TextFieldState,
    onEvent: (WordFormEvent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spacing = LocalAppSpacing.current
    val layout = LocalAppLayout.current
    val margin = if (layout == AppLayout.COMPACT) spacing.l else spacing.xl
    val title = stringResource(if (state.isEditing) R.string.word_form_edit else R.string.word_form_new)
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                // Donde no hay tirador encima, el hueco lo pone el formulario.
                .padding(top = if (layout == AppLayout.SHORT || layout == AppLayout.EXPANDED) spacing.s else 0.dp, bottom = spacing.l)
                .semantics { paneTitle = title },
        verticalArrangement = Arrangement.spacedBy(spacing.m),
    ) {
        // La X lleva su propio margen hasta los 48 dp.
        Header(
            title = title,
            onDeleteClick = { onEvent(WordFormEvent.DeleteClicked) }.takeIf { state.isEditing },
            onCloseClick = { onEvent(WordFormEvent.CloseRequested) },
            modifier = Modifier.padding(start = margin, end = margin - spacing.m),
        )
        if (layout == AppLayout.SHORT) {
            Row(
                modifier = Modifier.weight(1f, fill = false).padding(horizontal = margin),
                horizontalArrangement = Arrangement.spacedBy(spacing.xl),
            ) {
                ScrollingColumn(Modifier.weight(1f)) { Fields(state, termField, translationField, onEvent) }
                Column(Modifier.weight(1f), Arrangement.spacedBy(spacing.m)) {
                    ScrollingColumn(Modifier.weight(1f, fill = false)) { PartOfSpeechPicker(state.partOfSpeech, onEvent) }
                    SaveButton(state, onEvent)
                }
            }
        } else {
            ScrollingColumn(Modifier.weight(1f, fill = false).padding(horizontal = margin)) {
                Fields(state, termField, translationField, onEvent)
                PartOfSpeechPicker(state.partOfSpeech, onEvent)
            }
            Column(Modifier.padding(horizontal = margin), Arrangement.spacedBy(spacing.m)) { SaveButton(state, onEvent) }
        }
    }
    when (val dialog = state.dialog) {
        is WordFormDialog.Duplicate -> {
            DuplicateDialog(dialog, onEvent)
        }

        WordFormDialog.DiscardChanges -> {
            DiscardDialog(state.isEditing, onEvent)
        }

        null -> {}
    }
}

@Composable
private fun DuplicateDialog(
    dialog: WordFormDialog.Duplicate,
    onEvent: (WordFormEvent) -> Unit,
) = ConfirmDialog(
    title = stringResource(R.string.word_form_duplicate),
    text = stringResource(R.string.word_form_duplicate_word, dialog.term, dialog.translation),
    actions =
        listOf(
            DialogAction(stringResource(R.string.word_form_duplicate_edit)) { onEvent(WordFormEvent.OpenDuplicateClicked) },
            DialogAction(stringResource(R.string.cancel)) { onEvent(WordFormEvent.DialogDismissed) },
        ),
    onDismissRequest = { onEvent(WordFormEvent.DialogDismissed) },
)

@Composable
private fun DiscardDialog(
    isEditing: Boolean,
    onEvent: (WordFormEvent) -> Unit,
) = ConfirmDialog(
    title = stringResource(if (isEditing) R.string.word_form_discard_changes else R.string.word_form_discard_word),
    actions =
        listOf(
            DialogAction(stringResource(R.string.word_form_keep_editing)) { onEvent(WordFormEvent.DialogDismissed) },
            DialogAction(stringResource(R.string.word_form_discard), isDestructive = true) { onEvent(WordFormEvent.DiscardConfirmed) },
        ),
    onDismissRequest = { onEvent(WordFormEvent.DialogDismissed) },
)

@Composable
private fun Header(
    title: String,
    onDeleteClick: (() -> Unit)?,
    onCloseClick: () -> Unit,
    modifier: Modifier = Modifier,
) = Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    Text(title, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    if (onDeleteClick != null) {
        IconButton(onClick = onDeleteClick) {
            Icon(
                painter = painterResource(R.drawable.ic_delete),
                contentDescription = stringResource(R.string.delete),
                tint = MaterialTheme.colorScheme.error,
            )
        }
    }
    IconButton(onClick = onCloseClick) {
        Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.close))
    }
}

@Composable
private fun ScrollingColumn(
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) = Column(modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(LocalAppSpacing.current.m), content = content)

@Composable
private fun Fields(
    state: WordFormUiState,
    termField: TextFieldState,
    translationField: TextFieldState,
    onEvent: (WordFormEvent) -> Unit,
) {
    val termFocus = remember { FocusRequester() }
    val translationFocus = remember { FocusRequester() }
    // Solo al abrirlo con una palabra nueva o al vaciarlo: al girar, el foco podría estar ya en otro campo.
    var hasTakenFocus by rememberSaveable(state.clearedCount) { mutableStateOf(state.isEditing) }
    val window = LocalWindowInfo.current
    LaunchedEffect(window, state.clearedCount) {
        if (hasTakenFocus) return@LaunchedEffect
        // El sheet es otra ventana: si el campo toma el foco antes que ella, el teclado puede no abrirse.
        snapshotFlow { window.isWindowFocused }.first { it }
        termFocus.requestFocus()
        hasTakenFocus = true
    }
    AppTextField(
        state = termField,
        label = stringResource(R.string.word_form_term),
        modifier = Modifier.focusRequester(termFocus),
        errorMessage = state.termError?.text(),
        keyboardOptions = fieldKeyboard(ImeAction.Done),
        onKeyboardAction =
            KeyboardActionHandler {
                onEvent(WordFormEvent.TermImeDone)
                translationFocus.requestFocus()
            },
    )
    // Juntos: cerrada, la zona de sugerencias no deja hueco.
    Column {
        AppTextField(
            state = translationField,
            label = stringResource(R.string.word_form_translation),
            modifier = Modifier.focusRequester(translationFocus),
            errorMessage = state.translationError?.text(),
            keyboardOptions = fieldKeyboard(ImeAction.Done),
        )
        SuggestionsZone(state.suggestions, onSelect = { onEvent(WordFormEvent.CandidateSelected(it)) })
    }
}

private fun <T> suggestionsAnimation() = tween<T>(SUGGESTIONS_ANIMATION_MILLIS, easing = EaseOut)

/** Se despliega y se repliega con una animación, y su alto se adapta a lo que haya. */
@Composable
private fun ColumnScope.SuggestionsZone(
    suggestions: SuggestionsUi,
    onSelect: (Int) -> Unit,
) {
    // Mientras se repliega sigue lo último que había.
    var lastShown by remember { mutableStateOf(suggestions) }
    if (suggestions != SuggestionsUi.Idle) lastShown = suggestions
    AnimatedVisibility(
        visible = suggestions != SuggestionsUi.Idle,
        enter = expandVertically(suggestionsAnimation()) + fadeIn(suggestionsAnimation()),
        exit = shrinkVertically(suggestionsAnimation()) + fadeOut(suggestionsAnimation()),
    ) {
        Box(Modifier.fillMaxWidth().animateContentSize(suggestionsAnimation()).padding(top = LocalAppSpacing.current.m)) {
            when (val shown = lastShown) {
                SuggestionsUi.Idle -> {}

                SuggestionsUi.Loading -> {
                    Translating()
                }

                is SuggestionsUi.Candidates -> {
                    Candidates(shown, onSelect)
                }

                SuggestionsUi.NotFound -> {
                    Message(R.string.word_form_no_translation)
                }

                SuggestionsUi.ManualOnly -> {
                    Message(R.string.word_form_manual_only)
                }

                SuggestionsUi.Error -> {
                    Message(R.string.message_unexpected_error)
                }
            }
        }
    }
}

@Composable
private fun Translating() =
    Column(verticalArrangement = Arrangement.spacedBy(LocalAppSpacing.current.s)) {
        LinearProgressIndicator(Modifier.fillMaxWidth().height(6.dp))
        SuggestionsText(stringResource(R.string.word_form_translating))
    }

@Composable
private fun Candidates(
    candidates: SuggestionsUi.Candidates,
    onSelect: (Int) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(LocalAppSpacing.current.xs)) {
    if (candidates.isOffline) OfflineLabel()
    val count = candidates.items.size
    val description = pluralStringResource(R.plurals.word_form_translations, count, count)
    CandidateList(
        translations = candidates.items.map { it.translation }.toImmutableList(),
        selectedIndex = candidates.selectedIndex,
        onSelect = onSelect,
        modifier =
            Modifier.semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = description
            },
    )
}

@Composable
private fun OfflineLabel() =
    Row(horizontalArrangement = Arrangement.spacedBy(LocalAppSpacing.current.s), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(R.drawable.ic_cloud_off), contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Message(R.string.word_form_offline)
    }

@Composable
private fun Message(
    @StringRes text: Int,
) = SuggestionsText(stringResource(text), Modifier.semantics { liveRegion = LiveRegionMode.Polite })

@Composable
private fun SuggestionsText(
    text: String,
    modifier: Modifier = Modifier,
) = Text(text, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)

/** El teclado propone la primera letra en mayúscula, pero se puede quitar: lo escrito no se cambia. */
private fun fieldKeyboard(imeAction: ImeAction) = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = imeAction)

@Composable
private fun FieldError.text(): String =
    when (this) {
        FieldError.TOO_LONG -> pluralStringResource(R.plurals.word_form_too_long, WordRules.MAX_LENGTH, WordRules.MAX_LENGTH)
    }

@Composable
private fun PartOfSpeechPicker(
    selected: PartOfSpeech?,
    onEvent: (WordFormEvent) -> Unit,
) = Column {
    Text(
        text = stringResource(R.string.word_form_part_of_speech),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
    )
    // Sin hueco entre líneas: el área de 48 dp de cada chip ya las separa.
    FlowRow(horizontalArrangement = Arrangement.spacedBy(LocalAppSpacing.current.s)) {
        PartOfSpeech.entries.forEach {
            PartOfSpeechChip(it, selected = it == selected, onClick = { onEvent(WordFormEvent.PartOfSpeechToggled(it)) })
        }
    }
}

/** Con el aviso encima si no se ha podido guardar. */
@Composable
private fun SaveButton(
    state: WordFormUiState,
    onEvent: (WordFormEvent) -> Unit,
) {
    if (state.saveFailed) {
        Text(
            text = stringResource(R.string.message_unexpected_error),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.labelSmall,
        )
    }
    PrimaryButton(
        text = stringResource(R.string.word_form_save),
        onClick = { onEvent(WordFormEvent.SaveClicked) },
        modifier = Modifier.fillMaxWidth(),
        enabled = state.canSave,
    )
}

@ScreenPreviews
@Composable
private fun WordFormScreenPreview() = Preview(WordFormUiState(), term = "", translation = "")

@ScreenPreviews
@Composable
private fun FilledWordFormScreenPreview() =
    Preview(
        state =
            WordFormUiState(
                partOfSpeech = PartOfSpeech.NOUN,
                translationError = FieldError.TOO_LONG,
                saveFailed = true,
            ),
        term = "Umweg",
        translation = "un camino más largo que el directo",
    )

@ScreenPreviews
@Composable
private fun EditingWordFormScreenPreview() =
    Preview(WordFormUiState(isEditing = true, partOfSpeech = PartOfSpeech.NOUN), term = "Umweg", translation = "rodeo")

@ScreenPreviews
@Composable
private fun TranslatingWordFormScreenPreview() =
    Preview(WordFormUiState(suggestions = SuggestionsUi.Loading), term = "Umweg", translation = "")

@ScreenPreviews
@Composable
private fun TranslatedWordFormScreenPreview() =
    Preview(
        state =
            WordFormUiState(
                partOfSpeech = PartOfSpeech.NOUN,
                suggestions =
                    SuggestionsUi.Candidates(
                        items =
                            persistentListOf("rodeo", "desvío", "vuelta", "camino indirecto")
                                .map { TranslationCandidate(it, PartOfSpeech.NOUN) }
                                .toImmutableList(),
                        selectedIndex = 0,
                    ),
                canSave = true,
            ),
        term = "Umweg",
        translation = "rodeo",
    )

@ScreenPreviews
@Composable
private fun RetranslatedWordFormScreenPreview() =
    Preview(
        state =
            WordFormUiState(
                isEditing = true,
                partOfSpeech = PartOfSpeech.NOUN,
                suggestions =
                    SuggestionsUi.Candidates(
                        items =
                            persistentListOf("Desvíos", "Vueltas")
                                .map { TranslationCandidate(it, PartOfSpeech.NOUN) }
                                .toImmutableList(),
                        selectedIndex = null,
                    ),
                canSave = true,
            ),
        term = "Umwege",
        translation = "Rodeo",
    )

@ScreenPreviews
@Composable
private fun NotFoundWordFormScreenPreview() =
    Preview(WordFormUiState(suggestions = SuggestionsUi.NotFound), term = "Umwegg", translation = "")

@ScreenPreviews
@Composable
private fun OfflineWordFormScreenPreview() =
    Preview(
        state =
            WordFormUiState(
                suggestions =
                    SuggestionsUi.Candidates(
                        items = persistentListOf(TranslationCandidate("Rodeo", partOfSpeech = null)),
                        selectedIndex = 0,
                        isOffline = true,
                    ),
                canSave = true,
            ),
        term = "Umweg",
        translation = "Rodeo",
    )

@ScreenPreviews
@Composable
private fun ManualOnlyWordFormScreenPreview() =
    Preview(WordFormUiState(suggestions = SuggestionsUi.ManualOnly), term = "Umweg", translation = "")

@ScreenPreviews
@Composable
private fun FailedTranslationWordFormScreenPreview() =
    Preview(WordFormUiState(suggestions = SuggestionsUi.Error), term = "Umweg", translation = "")

/** En un sheet o en un panel como los de la app, que no se pueden usar aquí. */
@Composable
private fun Preview(
    state: WordFormUiState,
    term: String,
    translation: String,
) = AppTheme {
    ProvideAppLayout {
        val isPanel = LocalAppLayout.current == AppLayout.EXPANDED
        val sheetMaxWidth = if (LocalAppLayout.current == AppLayout.SHORT) 760.dp else 640.dp
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest) {
            Box(Modifier.fillMaxSize(), if (isPanel) Alignment.CenterEnd else Alignment.BottomCenter) {
                Surface(
                    modifier = if (isPanel) Modifier.fillMaxSize(0.6f) else Modifier.widthIn(max = sheetMaxWidth),
                    color = MaterialTheme.colorScheme.run { if (isPanel) surfaceContainer else surface },
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    shape = MaterialTheme.shapes.extraLarge,
                ) {
                    WordFormContent(state, TextFieldState(term), TextFieldState(translation), onEvent = {})
                }
            }
        }
    }
}
