package com.translateme.alvaro.app

import android.content.res.Resources
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.translateme.alvaro.R
import com.translateme.alvaro.ui.components.AppScaffold
import com.translateme.alvaro.ui.components.LocalAppLayout
import com.translateme.alvaro.ui.components.ScreenPreviews
import com.translateme.alvaro.ui.navigation.TopLevelKey
import com.translateme.alvaro.ui.navigation.VocabularyKey
import com.translateme.alvaro.ui.theme.AppTheme
import kotlinx.coroutines.flow.first

/** Las cuatro pilas principales, con su navegación y los avisos entre pantallas. */
@Composable
fun MainNavigation(
    userMessages: UserMessages,
    backStacks: MainBackStacks = rememberMainBackStacks(),
    entryProvider: (NavKey, SnackbarHostState) -> NavEntry<NavKey> = ::mainEntry,
) {
    // Cada pantalla pone su SnackbarHost, pero el estado es común: el aviso sale en la que se ve.
    val snackbarHostState = remember { SnackbarHostState() }
    ShowUserMessages(userMessages, snackbarHostState)

    // Se decoran las cuatro pilas, también las que no se ven: así conservan el scroll y los ViewModels.
    val entries =
        backStacks.stacks.mapValues { (destination, stack) ->
            key(destination) {
                rememberDecoratedNavEntries(
                    backStack = stack,
                    entryDecorators =
                        listOf(
                            rememberSaveableStateHolderNavEntryDecorator(),
                            rememberViewModelStoreNavEntryDecorator(),
                        ),
                    entryProvider = { entryProvider(it, snackbarHostState) },
                )
            }
        }

    AppScaffold(
        selected = backStacks.selected,
        isNavigationVisible = backStacks.visibleKey.showsMainNavigation,
        onSelect = backStacks::select,
    ) {
        val layout = LocalAppLayout.current
        NavDisplay(
            entries = visibleEntries(entries, backStacks.selected),
            sceneStrategies = remember(layout) { listOf(TwoPaneSceneStrategy(layout), BottomSheetSceneStrategy(layout)) },
            onBack = backStacks::goBack,
        )
    }
}

/** Vocabulario queda debajo de los demás destinos: es a donde vuelve atrás. */
private fun visibleEntries(
    entries: Map<TopLevelKey, List<NavEntry<NavKey>>>,
    selected: TopLevelKey,
): List<NavEntry<NavKey>> =
    if (selected == VocabularyKey) {
        entries.getValue(VocabularyKey)
    } else {
        entries.getValue(VocabularyKey) + entries.getValue(selected)
    }

@Composable
private fun ShowUserMessages(
    userMessages: UserMessages,
    snackbarHostState: SnackbarHostState,
) {
    val resources = LocalResources.current
    LaunchedEffect(userMessages, snackbarHostState, resources) {
        while (true) {
            val message = userMessages.pending.first { it.isNotEmpty() }.first()
            snackbarHostState.showSnackbar(message.text(resources))
            userMessages.consumeFirst()
        }
    }
}

private fun UserMessage.text(resources: Resources): String =
    when (this) {
        UserMessage.GameInterrupted -> resources.getString(R.string.message_game_interrupted)
    }

/** Las claves secundarias se añaden con sus pantallas; hasta entonces nada las abre. */
private fun mainEntry(
    key: NavKey,
    snackbarHostState: SnackbarHostState,
): NavEntry<NavKey> =
    when (key) {
        VocabularyKey -> NavEntry(key, metadata = TwoPaneSceneStrategy.list()) { ProvisionalScreen(VocabularyKey, snackbarHostState) }
        is TopLevelKey -> NavEntry(key) { ProvisionalScreen(key, snackbarHostState) }
        else -> error("Falta la pantalla de $key")
    }

@ScreenPreviews
@Composable
private fun MainNavigationScreenPreview() {
    AppTheme { MainNavigation(remember { UserMessages() }) }
}
