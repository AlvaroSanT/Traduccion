package com.translateme.alvaro.app

import android.content.res.Resources
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalResources
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.translateme.alvaro.R
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.feature.game.AbortReason
import com.translateme.alvaro.feature.game.GameRoute
import com.translateme.alvaro.feature.game.GameViewModel
import com.translateme.alvaro.feature.home.HomeRoute
import com.translateme.alvaro.feature.language.LanguagePickerRoute
import com.translateme.alvaro.feature.language.LanguagePickerViewModel
import com.translateme.alvaro.feature.practice.PracticeRoute
import com.translateme.alvaro.feature.practice.PracticeViewModel
import com.translateme.alvaro.feature.profile.ProfileRoute
import com.translateme.alvaro.feature.settings.LicensesRoute
import com.translateme.alvaro.feature.settings.SettingsRoute
import com.translateme.alvaro.feature.vocabulary.VocabularyRoute
import com.translateme.alvaro.feature.vocabulary.VocabularyViewModel
import com.translateme.alvaro.feature.vocabulary.WordFormRoute
import com.translateme.alvaro.feature.vocabulary.WordFormViewModel
import com.translateme.alvaro.ui.components.AppScaffold
import com.translateme.alvaro.ui.components.LocalAppLayout
import com.translateme.alvaro.ui.components.ScreenPreviews
import com.translateme.alvaro.ui.navigation.HomeKey
import com.translateme.alvaro.ui.navigation.PracticeKey
import com.translateme.alvaro.ui.navigation.ProfileKey
import com.translateme.alvaro.ui.navigation.TopLevelKey
import com.translateme.alvaro.ui.navigation.VocabularyKey
import com.translateme.alvaro.ui.theme.AppTheme
import kotlinx.coroutines.flow.first

/**
 * Las cuatro pilas principales, con su navegación y los avisos entre pantallas. [onVocabularyLeft] avisa al salir de
 * Vocabulario; abrir el formulario no es salir.
 */
@Composable
fun MainNavigation(
    userMessages: UserMessages,
    backStacks: MainBackStacks = rememberMainBackStacks(),
    isVocabularyEmpty: MutableState<Boolean> = rememberSaveable { mutableStateOf(false) },
    onVocabularyLeft: () -> Unit = {},
    entryProvider: (NavKey, SnackbarHostState) -> NavEntry<NavKey> = { key, state ->
        mainEntry(key, state, backStacks, userMessages, onVocabularyEmptyChange = { isVocabularyEmpty.value = it })
    },
) {
    // Cada pantalla pone su SnackbarHost, pero el estado es común: el aviso sale en la que se ve.
    val snackbarHostState = remember { SnackbarHostState() }
    ShowUserMessages(userMessages, snackbarHostState)

    val currentOnVocabularyLeft by rememberUpdatedState(onVocabularyLeft)
    val isInVocabulary = backStacks.isInVocabulary
    LaunchedEffect(isInVocabulary) { if (!isInVocabulary) currentOnVocabularyLeft() }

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
                    entryProvider = { entryProvider(it, snackbarHostState).markMainNavigation(it) },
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
            sceneStrategies =
                remember(layout, isVocabularyEmpty) {
                    listOf(TwoPaneSceneStrategy(layout) { isVocabularyEmpty.value }, BottomSheetSceneStrategy(layout))
                },
            sceneDecoratorStrategies = remember { listOf(MainNavigationSceneDecorator()) },
            onBack = backStacks::goBack,
        )
    }
}

private fun NavEntry<NavKey>.markMainNavigation(key: NavKey): NavEntry<NavKey> =
    if (key.showsMainNavigation) {
        NavEntry(key, contentKey, metadata + MainNavigationSceneDecorator.mainNavigation()) { Content() }
    } else {
        this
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
        UserMessage.NotEnoughWords -> resources.getString(R.string.message_not_enough_words)
        UserMessage.WordDeleted -> resources.getString(R.string.message_word_deleted)
        is UserMessage.DownloadingLanguage -> resources.getString(R.string.message_downloading_language, languageName, megabytes)
        UserMessage.UnexpectedError -> resources.getString(R.string.message_unexpected_error)
    }

/**
 * Las demás claves secundarias se añaden con sus pantallas; hasta entonces nada las abre. Los ViewModels son parámetros
 * para que los tests pongan los suyos.
 */
internal fun mainEntry(
    key: NavKey,
    snackbarHostState: SnackbarHostState,
    backStacks: MainBackStacks,
    userMessages: UserMessages,
    onVocabularyEmptyChange: (Boolean) -> Unit,
    vocabularyViewModel: @Composable () -> VocabularyViewModel = { hiltViewModel() },
    wordFormViewModel: @Composable (wordId: String?) -> WordFormViewModel = { wordId ->
        hiltViewModel<WordFormViewModel, WordFormViewModel.Factory> { it.create(wordId) }
    },
    practiceViewModel: @Composable () -> PracticeViewModel = { hiltViewModel() },
    gameViewModel: @Composable (GameMode) -> GameViewModel = { mode ->
        hiltViewModel<GameViewModel, GameViewModel.Factory> { it.create(mode) }
    },
    languagePickerViewModel: @Composable (isFirstTime: Boolean) -> LanguagePickerViewModel = { hiltLanguagePickerViewModel(it) },
): NavEntry<NavKey> =
    when (key) {
        HomeKey -> {
            NavEntry(key) { HomeRoute(hiltViewModel(), snackbarHostState) }
        }

        VocabularyKey -> {
            NavEntry(key, metadata = TwoPaneSceneStrategy.list()) {
                VocabularyRoute(
                    viewModel = vocabularyViewModel(),
                    onEmptyChange = onVocabularyEmptyChange,
                    onLanguageClick = backStacks::openLanguagePicker,
                    onAddClick = backStacks::openWordForm,
                    onWordClick = backStacks::openWord,
                    onDeleteWord = backStacks::closeWord,
                    selectedWordId = (backStacks.visibleKey as? WordFormKey)?.wordId,
                    snackbarHostState = snackbarHostState,
                )
            }
        }

        is LanguagePickerKey -> {
            NavEntry(key) {
                val close = backStacks::closeLanguagePicker
                LanguagePickerRoute(languagePickerViewModel(key.isFirstTime), onBackClick = close, onFinished = close, snackbarHostState)
            }
        }

        is WordFormKey -> {
            // Una palabra nueva se abre del todo con el teclado; al editar no sale solo, y a media altura no se vería "Guardar".
            val sheet = BottomSheetSceneStrategy.bottomSheet(skipPartiallyExpanded = key.wordId != null)
            NavEntry(key, metadata = TwoPaneSceneStrategy.detail() + sheet) {
                WordFormRoute(
                    viewModel = wordFormViewModel(key.wordId),
                    requests = backStacks.wordFormRequests,
                    onClose = backStacks::closeWordForm,
                    onOpenWord = backStacks::replaceWordForm,
                    onLeave = backStacks::leaveWordForm,
                    onChangeLanguage = backStacks::leaveWordFormForLanguagePicker,
                    onWordDeleted = { userMessages.send(UserMessage.WordDeleted) },
                )
            }
        }

        ProfileKey -> {
            NavEntry(key) { ProfileRoute(hiltViewModel(), { backStacks.open(SettingsKey) }, snackbarHostState) }
        }

        PracticeKey -> {
            NavEntry(key) {
                PracticeRoute(practiceViewModel(), backStacks::openGame, backStacks::addWords, snackbarHostState)
            }
        }

        is GameKey -> {
            NavEntry(key) {
                GameRoute(
                    viewModel = gameViewModel(key.mode),
                    onAborted = { reason ->
                        backStacks.closeGame()
                        reason.message?.let(userMessages::send)
                    },
                    onBackClick = backStacks::closeGame,
                    snackbarHostState = snackbarHostState,
                )
            }
        }

        SettingsKey -> {
            NavEntry(key) {
                SettingsRoute(hiltViewModel(), backStacks::goBack, { backStacks.open(LicensesKey) }, snackbarHostState)
            }
        }

        LicensesKey -> {
            NavEntry(key) { LicensesRoute(backStacks::goBack, snackbarHostState) }
        }

        else -> {
            error("Falta la pantalla de $key")
        }
    }

private val AbortReason.message: UserMessage?
    get() =
        when (this) {
            AbortReason.INTERRUPTED -> UserMessage.GameInterrupted
            AbortReason.SUMMARY_CLOSED -> null
            AbortReason.NOT_ENOUGH_WORDS -> UserMessage.NotEnoughWords
            AbortReason.UNEXPECTED -> UserMessage.UnexpectedError
        }

@ScreenPreviews
@Composable
private fun MainNavigationScreenPreview() {
    AppTheme {
        // Sin Hilt no hay ViewModels: solo se ve la navegación.
        MainNavigation(remember { UserMessages() }) { key, snackbarHostState ->
            NavEntry(key, metadata = TwoPaneSceneStrategy.list()) { ProvisionalScreen(R.string.destination_vocabulary, snackbarHostState) }
        }
    }
}
