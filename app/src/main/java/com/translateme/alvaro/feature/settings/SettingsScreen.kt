package com.translateme.alvaro.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.translateme.alvaro.R
import com.translateme.alvaro.ui.components.AppScaffold
import com.translateme.alvaro.ui.components.ComponentPreviews
import com.translateme.alvaro.ui.components.ConfirmDialog
import com.translateme.alvaro.ui.components.DialogAction
import com.translateme.alvaro.ui.components.LanguageUi
import com.translateme.alvaro.ui.components.ScreenPreviews
import com.translateme.alvaro.ui.components.SecondaryContentWidth
import com.translateme.alvaro.ui.components.SecondaryScreen
import com.translateme.alvaro.ui.navigation.ProfileKey
import com.translateme.alvaro.ui.theme.AppTheme
import com.translateme.alvaro.ui.theme.LocalAppSpacing

private val RowMinHeight = 56.dp
private const val DISABLED_ALPHA = 0.55f

@Composable
fun SettingsRoute(
    viewModel: SettingsViewModel,
    onBackClick: () -> Unit,
    onLicensesClick: () -> Unit,
    snackbarHostState: SnackbarHostState,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsScreen(state, viewModel::onEvent, onBackClick, onLicensesClick, snackbarHostState)
}

@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
    onBackClick: () -> Unit,
    onLicensesClick: () -> Unit,
    snackbarHostState: SnackbarHostState,
) {
    val messageText = state.message?.let { stringResource(it.text) }
    LaunchedEffect(state.message, messageText) {
        if (messageText != null) {
            snackbarHostState.showSnackbar(messageText)
            onEvent(SettingsEvent.MessageConsumed)
        }
    }
    SettingsList(state, onEvent, onBackClick, onLicensesClick, snackbarHostState)
    when (state.dialog) {
        SettingsDialog.DELETE_VOCABULARY -> {
            DeleteVocabularyDialog(state, onEvent)
        }

        null -> {}
    }
}

private val SettingsMessage.text: Int
    get() =
        when (this) {
            SettingsMessage.VOCABULARY_DELETED -> R.string.settings_vocabulary_deleted
            SettingsMessage.UNEXPECTED_ERROR -> R.string.message_unexpected_error
        }

/** Un invitado no tiene otros dispositivos. */
@Composable
private fun DeleteVocabularyDialog(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
) {
    val text = if (state.isGuest) R.plurals.settings_delete_vocabulary_text_guest else R.plurals.settings_delete_vocabulary_text
    ConfirmDialog(
        title = stringResource(R.string.settings_delete_vocabulary_title, state.language?.displayName.orEmpty()),
        text = pluralStringResource(text, state.wordCount, state.wordCount),
        actions =
            listOf(
                DialogAction(stringResource(R.string.delete), isDestructive = true) { onEvent(SettingsEvent.DeleteVocabularyConfirmed) },
                DialogAction(stringResource(R.string.cancel)) { onEvent(SettingsEvent.DialogDismissed) },
            ),
        onDismissRequest = { onEvent(SettingsEvent.DialogDismissed) },
    )
}

@Composable
private fun SettingsList(
    state: SettingsUiState,
    onEvent: (SettingsEvent) -> Unit,
    onBackClick: () -> Unit,
    onLicensesClick: () -> Unit,
    snackbarHostState: SnackbarHostState,
) = SecondaryScreen(stringResource(R.string.settings), onBackClick, snackbarHostState) {
    item {
        Section(stringResource(R.string.destination_vocabulary)) {
            ActionRow(
                text = deleteVocabularyText(state.language),
                onClick = { onEvent(SettingsEvent.DeleteVocabularyClicked) },
                subtitle = state.language?.let { pluralStringResource(R.plurals.word_count, state.wordCount, state.wordCount) },
                enabled = state.language != null && state.wordCount > 0,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
    item {
        Section(stringResource(R.string.settings_account)) {
            if (state.isGuest) {
                ActionRow(stringResource(R.string.settings_link_google), onClick = { onEvent(SettingsEvent.LinkGoogleClicked) })
            }
            ActionRow(stringResource(R.string.settings_sign_out), onClick = { onEvent(SettingsEvent.SignOutClicked) })
        }
    }
    item {
        Section(stringResource(R.string.settings_about)) {
            SettingsRow(
                text = stringResource(R.string.settings_version),
                subtitle = stringResource(R.string.settings_version_value, state.versionName, state.versionCode),
                modifier = Modifier.semantics(mergeDescendants = true) {},
            )
            ActionRow(stringResource(R.string.licenses), onLicensesClick)
        }
    }
}

@Composable
private fun deleteVocabularyText(language: LanguageUi?): String =
    if (language == null) {
        stringResource(R.string.settings_delete_vocabulary)
    } else {
        stringResource(R.string.settings_delete_language_vocabulary, language.displayName)
    }

@Composable
private fun Section(
    title: String,
    rows: @Composable ColumnScope.() -> Unit,
) {
    val spacing = LocalAppSpacing.current
    Column(SecondaryContentWidth.padding(top = spacing.l), Arrangement.spacedBy(spacing.s)) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceBright) {
            Column(content = rows)
        }
    }
}

@Composable
private fun ActionRow(
    text: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    enabled: Boolean = true,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    val disabledColor = MaterialTheme.colorScheme.onSurface.copy(alpha = DISABLED_ALPHA)
    SettingsRow(
        text = text,
        subtitle = subtitle,
        modifier = Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        color = if (enabled) color else disabledColor,
        subtitleColor = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else disabledColor,
    )
}

@Composable
private fun SettingsRow(
    text: String,
    subtitle: String?,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    subtitleColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    val spacing = LocalAppSpacing.current
    Column(
        modifier = modifier.fillMaxWidth().heightIn(min = RowMinHeight).padding(horizontal = spacing.l, vertical = spacing.m),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text, color = color, style = MaterialTheme.typography.bodyLarge)
        if (subtitle != null) Text(subtitle, color = subtitleColor, style = MaterialTheme.typography.bodySmall)
    }
}

@ScreenPreviews
@Composable
private fun SettingsScreenPreview() =
    Preview(SettingsUiState(LanguageUi("de", "Alemán"), wordCount = 124, isGuest = true, versionName = "0.1.0", versionCode = 1))

/** Con cuenta de Google y sin nada que borrar. */
@ComponentPreviews
@Composable
private fun SettingsEmptyPreview() = Preview(SettingsUiState(LanguageUi("de", "Alemán"), versionName = "0.1.0", versionCode = 1))

@Composable
private fun Preview(state: SettingsUiState) =
    AppTheme {
        AppScaffold(selected = ProfileKey, isNavigationVisible = false, onSelect = {}) {
            SettingsScreen(state, onEvent = {}, onBackClick = {}, onLicensesClick = {}, remember { SnackbarHostState() })
        }
    }
