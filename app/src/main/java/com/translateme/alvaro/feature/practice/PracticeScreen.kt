package com.translateme.alvaro.feature.practice

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.translateme.alvaro.R
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.ui.components.AddButton
import com.translateme.alvaro.ui.components.AddButtonHeight
import com.translateme.alvaro.ui.components.AppLayout
import com.translateme.alvaro.ui.components.AppScaffold
import com.translateme.alvaro.ui.components.AppSnackbarHost
import com.translateme.alvaro.ui.components.DueWordsCard
import com.translateme.alvaro.ui.components.FullScreenLoading
import com.translateme.alvaro.ui.components.GameModeCard
import com.translateme.alvaro.ui.components.LocalAppLayout
import com.translateme.alvaro.ui.components.MainNavigationArea
import com.translateme.alvaro.ui.components.MissingWordsCard
import com.translateme.alvaro.ui.components.ScreenPreviews
import com.translateme.alvaro.ui.components.SecondaryContentWidth
import com.translateme.alvaro.ui.navigation.PracticeKey
import com.translateme.alvaro.ui.theme.AppTheme
import com.translateme.alvaro.ui.theme.LocalAppSpacing
import kotlinx.collections.immutable.persistentListOf

@Composable
fun PracticeRoute(
    viewModel: PracticeViewModel,
    onModeClick: (GameMode) -> Unit,
    onAddWordsClick: () -> Unit,
    snackbarHostState: SnackbarHostState,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    PracticeScreen(state, onModeClick, onAddWordsClick, snackbarHostState)
}

/** Sin eventos: todo lo que se toca solo navega. */
@Composable
fun PracticeScreen(
    state: PracticeUiState,
    onModeClick: (GameMode) -> Unit,
    onAddWordsClick: () -> Unit,
    snackbarHostState: SnackbarHostState,
) {
    val name = stringResource(R.string.destination_practice)
    val spacing = LocalAppSpacing.current
    Scaffold(
        modifier = Modifier.semantics { paneTitle = name },
        snackbarHost = { AppSnackbarHost(snackbarHostState) },
        floatingActionButton = { if (!state.isLoading) AddButton(stringResource(R.string.practice_add_words), onAddWordsClick) },
    ) { padding ->
        if (state.isLoading) {
            FullScreenLoading(Modifier.padding(padding))
            return@Scaffold
        }
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(padding)
                    .padding(if (LocalAppLayout.current == AppLayout.COMPACT) spacing.l else spacing.xl)
                    // Para que el botón de añadir no tape el último modo.
                    .padding(bottom = AddButtonHeight + spacing.l),
            verticalArrangement = Arrangement.spacedBy(spacing.m),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (state.dueCount > 0) DueWordsCard(state.dueCount, SecondaryContentWidth)
            if (state.missingWords > 0) MissingWordsCard(state.missingWords, SecondaryContentWidth)
            GameModes(state, onModeClick)
        }
    }
}

@Composable
private fun GameModes(
    state: PracticeUiState,
    onModeClick: (GameMode) -> Unit,
) {
    val gap = Arrangement.spacedBy(LocalAppSpacing.current.m)
    val card = @Composable { mode: GameModeUi, modifier: Modifier ->
        GameModeCard(mode.mode, mode.description(), { onModeClick(mode.mode) }, modifier, enabled = state.missingWords == 0)
    }
    if (LocalAppLayout.current == AppLayout.COMPACT) {
        Column(SecondaryContentWidth, gap) { state.modes.forEach { card(it, Modifier.fillMaxWidth()) } }
    } else {
        // Todas con el alto de la más alta, aunque un texto ocupe más líneas.
        Row(SecondaryContentWidth.height(IntrinsicSize.Max), gap) {
            state.modes.forEach { card(it, Modifier.weight(1f).fillMaxHeight()) }
        }
    }
}

@Composable
private fun GameModeUi.description(): String =
    when (this) {
        is GameModeUi.Survival -> pluralStringResource(R.plurals.game_survival_description, lives, lives)
        is GameModeUi.TimeAttack -> stringResource(R.string.game_time_attack_description, initialSeconds, bonusSeconds)
    }

@ScreenPreviews
@Composable
private fun PracticeScreenPreview() = Preview(dueCount = 12, missingWords = 0)

@ScreenPreviews
@Composable
private fun NotEnoughWordsPracticeScreenPreview() = Preview(dueCount = 0, missingWords = 1)

@Composable
private fun Preview(
    dueCount: Int,
    missingWords: Int,
) = AppTheme {
    AppScaffold(selected = PracticeKey, isNavigationVisible = true, onSelect = {}) {
        MainNavigationArea {
            PracticeScreen(
                state =
                    PracticeUiState(
                        isLoading = false,
                        dueCount = dueCount,
                        missingWords = missingWords,
                        modes =
                            persistentListOf(
                                GameModeUi.Survival(lives = 3),
                                GameModeUi.TimeAttack(initialSeconds = 15, bonusSeconds = 3),
                            ),
                    ),
                onModeClick = {},
                onAddWordsClick = {},
                snackbarHostState = remember { SnackbarHostState() },
            )
        }
    }
}
