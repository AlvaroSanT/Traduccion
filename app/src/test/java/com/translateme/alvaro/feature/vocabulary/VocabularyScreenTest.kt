package com.translateme.alvaro.feature.vocabulary

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTouchHeightIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import com.translateme.alvaro.IdleMainLooperRule
import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import com.translateme.alvaro.domain.language.FakeModelRepository
import com.translateme.alvaro.domain.language.ModelStatus
import com.translateme.alvaro.domain.language.ObserveActiveLanguage
import com.translateme.alvaro.domain.language.ObserveModelStatus
import com.translateme.alvaro.domain.srs.MasteryLevel
import com.translateme.alvaro.domain.srs.SrsConfig
import com.translateme.alvaro.domain.vocabulary.ConfirmDeletions
import com.translateme.alvaro.domain.vocabulary.DeleteWord
import com.translateme.alvaro.domain.vocabulary.FakeVocabularyRepository
import com.translateme.alvaro.domain.vocabulary.ObservePendingDeletionCount
import com.translateme.alvaro.domain.vocabulary.ObserveVocabulary
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import com.translateme.alvaro.domain.vocabulary.UndoDeletions
import com.translateme.alvaro.domain.vocabulary.WordSort
import com.translateme.alvaro.domain.vocabulary.newWord
import com.translateme.alvaro.feature.home.HomeScreen
import com.translateme.alvaro.feature.home.HomeUiState
import com.translateme.alvaro.feature.profile.ProfileScreen
import com.translateme.alvaro.feature.profile.ProfileUiState
import com.translateme.alvaro.ui.components.LanguageUi
import com.translateme.alvaro.ui.components.ProvideAppLayout
import com.translateme.alvaro.ui.theme.AppTheme
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Clock
import java.time.Instant
import java.util.Locale

private const val EMPTY = "Aún no tienes palabras en Alemán"
private const val HOME_MESSAGE = "Aquí verás las novedades de tus amigos."
private const val SEARCH = "Buscar palabra"
private const val SHORT = "es-rES-w891dp-h411dp-land-hdpi"

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-rES-w411dp-h891dp-hdpi")
class VocabularyScreenTest {
    @get:Rule(order = 0)
    val idleMainLooper = IdleMainLooperRule()

    @get:Rule(order = 1)
    val compose = createComposeRule()

    private val german = LanguageUi("de", "Alemán")
    private val clicks = mutableListOf<String>()
    private val events = mutableListOf<VocabularyEvent>()
    private val searchField = TextFieldState()
    private var selectedWordId by mutableStateOf<String?>(null)
    private var state by mutableStateOf(VocabularyUiState(german, words(50)))

    /** Un aviso abierto al acabar bloquearía el test siguiente. */
    @After
    fun closeSnackbar() {
        compose.mainClock.advanceTimeBy(15_000)
        compose.waitForIdle()
    }

    @Test
    fun `muestra el idioma, el contador, cada palabra y Añadir`() {
        state =
            VocabularyUiState(
                german,
                VocabularyContent.Words(
                    listOf(
                        WordItemUi("1", "Umweg", "rodeo", PartOfSpeech.NOUN, MasteryLevel.REVIEW),
                        WordItemUi("2", "doch", "sí", partOfSpeech = null, MasteryLevel.NEW),
                    ).toImmutableList(),
                ),
            )
        show()

        listOf("Alemán", "2 palabras", "Umweg, rodeo, Sustantivo, En repaso", "doch, sí, Nueva", "Añadir").forEach {
            compose.onNodeWithText(it).assertIsDisplayed()
        }
    }

    @Test
    fun `con una sola palabra el contador va en singular`() {
        state = VocabularyUiState(german, words(1))
        show()

        compose.onNodeWithText("1 palabra").assertIsDisplayed()
    }

    @Test
    fun `sin palabras solo estan el mensaje, el idioma y Añadir`() {
        state = VocabularyUiState(german, VocabularyContent.Empty)
        show()

        listOf(EMPTY, "Alemán", "Añadir").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).assertCountEquals(3)
        compose.onAllNodes(hasClickAction()).assertCountEquals(2)
    }

    @Test
    fun `el idioma y Añadir avisan al tocarlos, con palabras y sin ellas`() {
        show()
        listOf("Alemán", "Añadir").forEach { compose.onNodeWithText(it).assertHeightIsAtLeast(48.dp).performClick() }

        state = VocabularyUiState(german, VocabularyContent.Empty)
        listOf("Alemán", "Añadir").forEach { compose.onNodeWithText(it).assertHeightIsAtLeast(48.dp).performClick() }

        assertEquals(listOf("idioma", "añadir", "idioma", "añadir"), clicks)
    }

    @Test
    fun `tocar una palabra dice cual es`() {
        show()

        compose.onNodeWithText("palabra2, word", substring = true).assertHeightIsAtLeast(48.dp).performClick()

        assertEquals(listOf("palabra 2"), clicks)
    }

    @Test
    @Config(qualifiers = "es-rES-w1280dp-h800dp-land-hdpi")
    fun `con dos paneles resalta la palabra abierta`() {
        selectedWordId = "2"
        show()

        compose.onNode(isSelected()).assertTextContains("palabra2, word", substring = true)

        selectedWordId = null
        compose.onNode(isSelected()).assertDoesNotExist()
    }

    @Test
    fun `con el formulario en un sheet no resalta ninguna`() {
        selectedWordId = "2"
        show()

        compose.onNode(isSelected()).assertDoesNotExist()
    }

    @Test
    fun `mientras carga no dice que este vacio`() {
        compose.mainClock.autoAdvance = false
        state = VocabularyUiState()
        show()

        compose.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo.Indeterminate)).assertIsDisplayed()
        compose.onNodeWithText("Añadir").assertDoesNotExist()
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text)).assertCountEquals(0)
    }

    @Test
    fun `una palabra nueva aparece arriba sin recargar`() {
        show()
        val items = (state.content as VocabularyContent.Words).items

        state = state.copy(content = VocabularyContent.Words((listOf(item(99)) + items).toImmutableList()))

        compose.onNodeWithText("palabra99", substring = true).assertIsDisplayed()
        compose.onNodeWithText("51 palabras").assertIsDisplayed()
    }

    @Test
    fun `al final de la lista Añadir no tapa la ultima palabra`() {
        show()

        repeat(20) { compose.onNode(hasScrollToNodeAction()).performTouchInput { swipeUp() } }

        val last = compose.onNodeWithText("palabra49", substring = true).assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(last.bottom <= compose.onNodeWithText("Añadir").getUnclippedBoundsInRoot().top)
    }

    @Test
    fun `la posicion de la lista sobrevive a recrear la pantalla`() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { Screen() }
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("palabra40", substring = true))

        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("palabra40", substring = true).assertIsDisplayed()
    }

    @Test
    fun `el idioma sigue a la vista al bajar`() {
        show()

        compose.onNode(hasScrollToNodeAction()).performTouchInput { swipeUp() }

        compose.onNodeWithText("Alemán").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = SHORT)
    fun `en SHORT la barra se oculta al bajar y vuelve al subir`() {
        show()
        compose.onNodeWithText("Alemán").assertIsDisplayed()

        compose.onNode(hasScrollToNodeAction()).performTouchInput { swipeUp() }
        compose.onNodeWithText("Alemán").assertIsNotDisplayed()

        compose.onNode(hasScrollToNodeAction()).performTouchInput { swipeDown(startY = centerY, endY = centerY + 150) }
        compose.onNodeWithText("Alemán").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = SHORT)
    fun `en SHORT la barra vuelve si el vocabulario se queda vacio`() {
        show()
        compose.onNode(hasScrollToNodeAction()).performTouchInput { swipeUp() }

        state = VocabularyUiState(german, VocabularyContent.Empty)

        compose.onNodeWithText("Alemán").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "es-rES-w640dp-h200dp-land-hdpi", fontScale = 2f)
    fun `sin palabras, con poco alto y la fuente al 200 se llega al mensaje con scroll`() {
        state = VocabularyUiState(german, VocabularyContent.Empty)
        show()

        compose.onNodeWithText(EMPTY).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `sin palabras el mensaje queda a la misma altura que en Inicio`() = assertSameHeightAsHome("Alemán")

    @Test
    fun `con un idioma de nombre largo el mensaje queda a la misma altura que en Inicio`() = assertSameHeightAsHome("Portugués (Brasil)")

    @Test
    @Config(qualifiers = SHORT)
    fun `en SHORT sin palabras el mensaje queda a la misma altura que en Inicio`() = assertSameHeightAsHome("Alemán")

    @Test
    fun `el idioma se separa de arriba lo mismo que el icono de Ajustes en Perfil`() {
        var isVocabulary by mutableStateOf(false)
        compose.setContent {
            if (isVocabulary) Screen() else AppTheme { ProfileScreen(ProfileUiState, onSettingsClick = {}, SnackbarHostState()) }
        }
        val settings = compose.onNodeWithContentDescription("Ajustes").getUnclippedBoundsInRoot()
        // El botón mide 48 dp, pero lo que se ve es su icono de 24, centrado.
        val iconTop = (settings.top + settings.bottom) / 2 - 12.dp

        isVocabulary = true

        val language = compose.onNodeWithText("Alemán").getUnclippedBoundsInRoot()
        assertEquals(iconTop.value, language.top.value, 1f)
    }

    @Test
    fun `un error se cuenta en un aviso y se confirma al cerrarse`() {
        show()

        state = state.copy(errorMessage = VocabularyError.UNEXPECTED)
        compose.onNodeWithText("Algo ha fallado. Inténtalo de nuevo.").assertIsDisplayed()

        compose.mainClock.advanceTimeBy(15_000)
        compose.waitForIdle()
        assertEquals(listOf<VocabularyEvent>(VocabularyEvent.ErrorConsumed), events)
    }

    @Test
    fun `deslizar una palabra de derecha a izquierda la borra`() {
        show()

        wordNode(2).performTouchInput { swipeLeft() }
        compose.waitForIdle()

        assertEquals(listOf<VocabularyEvent>(VocabularyEvent.WordSwiped("2")), events)
        assertEquals(emptyList<String>(), clicks)
    }

    @Test
    fun `deslizar al reves o menos del 40 por ciento no borra, y la palabra vuelve a su sitio`() {
        show()
        val before = wordNode(2).getUnclippedBoundsInRoot()

        wordNode(2).performTouchInput { swipeRight() }
        // Despacio, para que no cuente la velocidad.
        wordNode(2).performTouchInput { swipe(center, center - Offset(width * 0.3f, 0f), durationMillis = 5_000) }
        compose.waitForIdle()

        assertEquals(emptyList<VocabularyEvent>(), events)
        assertEquals(before, wordNode(2).getUnclippedBoundsInRoot())
    }

    @Test
    @OptIn(ExperimentalTestApi::class)
    fun `una palabra se puede borrar desde las acciones de TalkBack`() {
        show()

        wordNode(2).performCustomAccessibilityActionWithLabel("Borrar")

        assertEquals(listOf<VocabularyEvent>(VocabularyEvent.WordSwiped("2")), events)
    }

    @Test
    fun `una palabra que vuelve al deshacer se ve en su sitio`() {
        show()
        val before = state
        val bounds = wordNode(2).getUnclippedBoundsInRoot()
        wordNode(2).performTouchInput { swipeLeft() }
        val rest = (before.content as VocabularyContent.Words).items.filterNot { it.id == "2" }
        state = before.copy(content = VocabularyContent.Words(rest.toImmutableList()), pendingDeletionCount = 1)
        compose.waitForIdle()
        wordNode(2).assertDoesNotExist()

        state = before
        compose.waitForIdle()

        wordNode(2).assertIsDisplayed()
        assertEquals(bounds, wordNode(2).getUnclippedBoundsInRoot())
    }

    @Test
    fun `si no se ha podido borrar la palabra vuelve a su sitio`() {
        show()
        val bounds = wordNode(2).getUnclippedBoundsInRoot()
        wordNode(2).performTouchInput { swipeLeft() }
        compose.waitForIdle()

        state = state.copy(errorMessage = VocabularyError.UNEXPECTED)
        compose.waitForIdle()

        assertEquals(bounds, wordNode(2).getUnclippedBoundsInRoot())
    }

    @Test
    fun `al borrar se ve el aviso, y Deshacer avisa sin hacerlo definitivo`() {
        show()
        state = state.copy(pendingDeletionCount = 1)
        compose.onNodeWithText("Palabra borrada").assertIsDisplayed()

        compose.onNodeWithText("Deshacer").assertTouchHeightIsEqualTo(48.dp).performClick()
        compose.waitForIdle()

        assertEquals(listOf<VocabularyEvent>(VocabularyEvent.UndoDeletionClicked), events)
        compose.onNodeWithText("Palabra borrada").assertDoesNotExist()
    }

    @Test
    fun `al borrar otra cambia el aviso y el tiempo vuelve a empezar`() {
        show()
        state = state.copy(pendingDeletionCount = 1)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(8_000)

        state = state.copy(pendingDeletionCount = 2)
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(8_000)

        compose.onNodeWithText("2 palabras borradas").assertIsDisplayed()
        compose.onNodeWithText("Palabra borrada").assertDoesNotExist()
        assertEquals(emptyList<VocabularyEvent>(), events)

        compose.mainClock.advanceTimeBy(5_000)
        compose.waitForIdle()
        compose.onNodeWithText("2 palabras borradas").assertDoesNotExist()
        assertEquals(listOf<VocabularyEvent>(VocabularyEvent.DeletionSnackbarDismissed), events)
    }

    @Test
    fun `al recrear la pantalla el aviso sigue y el borrado no es definitivo`() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent { Screen() }
        state = state.copy(pendingDeletionCount = 1)
        compose.onNodeWithText("Palabra borrada").assertIsDisplayed()

        restoration.emulateSavedInstanceStateRestore()

        compose.onNodeWithText("Palabra borrada").assertIsDisplayed()
        assertEquals(emptyList<VocabularyEvent>(), events)
    }

    @Test
    fun `al borrar la ultima palabra se ve el vocabulario vacio con el aviso`() {
        state = VocabularyUiState(german, VocabularyContent.Empty, pendingDeletionCount = 1)
        show()

        listOf(EMPTY, "Palabra borrada", "Deshacer").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
    }

    @Test
    fun `solo mientras se descarga, el boton de idioma lo indica, y se puede hacer de todo`() {
        state = state.copy(modelStatus = ModelStatus.DOWNLOADING)
        show()
        compose.onNode(hasText("Alemán") and hasStateDescription("Descargando…")).assertHasClickAction()
        compose.onNodeWithText("Añadir").assertHasClickAction()

        listOf(null, ModelStatus.READY, ModelStatus.WAITING_FOR_CONNECTION, ModelStatus.FAILED).forEach {
            state = state.copy(modelStatus = it)
            compose.onNode(hasStateDescription("Descargando…")).assertDoesNotExist()
        }
    }

    @Test
    fun `TalkBack anuncia el destino`() {
        show()

        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Vocabulario")).assertExists()
    }

    @Test
    fun `la raiz sabe si el vocabulario esta vacio, tambien cuando deja de estarlo`() {
        val accounts = FakeAccountRepository().apply { session.value = guestSession }
        val languages = FakeLanguageRepository().apply { active.value = mapOf("guest" to "de") }
        val vocabulary = FakeVocabularyRepository()
        val viewModel =
            VocabularyViewModel(
                ObserveVocabulary(accounts, languages, vocabulary, { Locale.forLanguageTag("es") }, SrsConfig(), FakeErrorReporter()),
                ObserveActiveLanguage(accounts, languages, FakeErrorReporter()),
                ObserveModelStatus(FakeModelRepository(), { Locale.forLanguageTag("es") }, FakeErrorReporter()),
                ObservePendingDeletionCount(accounts, vocabulary, FakeErrorReporter()),
                DeleteWord(accounts, vocabulary, Clock.systemUTC(), FakeErrorReporter()),
                UndoDeletions(accounts, vocabulary, FakeErrorReporter()),
                ConfirmDeletions(accounts, vocabulary, Clock.systemUTC(), FakeErrorReporter()),
                SrsConfig(),
                { Locale.forLanguageTag("es") },
                CoroutineScope(Dispatchers.Unconfined),
                SavedStateHandle(),
            )
        var isEmpty = false
        compose.setContent {
            AppTheme {
                ProvideAppLayout {
                    VocabularyRoute(
                        viewModel = viewModel,
                        onEmptyChange = { isEmpty = it },
                        onLanguageClick = {},
                        onAddClick = {},
                        onWordClick = {},
                        onDeleteWord = {},
                        selectedWordId = null,
                        snackbarHostState = remember { SnackbarHostState() },
                    )
                }
            }
        }
        compose.onNodeWithText(EMPTY).assertIsDisplayed()
        assertTrue(isEmpty)

        runBlocking { vocabulary.addWord("guest", newWord("1", "de", "Umweg", "rodeo", null, Locale.forLanguageTag("es"), Instant.EPOCH)) }

        compose.onNodeWithText("Umweg, rodeo, Nueva").assertIsDisplayed()
        assertEquals(false, isEmpty)
    }

    @Test
    fun `el menu de orden enseña los cuatro con el activo marcado, y al elegir avisa y se cierra`() {
        state = state.copy(sort = WordSort.ALPHABETICAL)
        show()
        val names = listOf("Recientes", "Alfabético", "Próximo repaso", "Más falladas")

        names.zip(WordSort.entries).forEach { (name, _) ->
            compose.onNodeWithContentDescription("Ordenar").assertTouchHeightIsEqualTo(48.dp).performClick()
            names.forEach {
                val item = compose.onNodeWithText(it).assertIsDisplayed().assertHeightIsAtLeast(48.dp)
                if (it == "Alfabético") item.assertIsSelected() else item.assertIsNotSelected()
            }

            compose.onNodeWithText(name).performClick()
            compose.waitForIdle()
            compose.onNodeWithText("Recientes").assertDoesNotExist()
        }

        assertEquals(WordSort.entries.map { VocabularyEvent.SortSelected(it) }, events)
    }

    @Test
    fun `los chips dicen cuales estan marcados y avisan al tocarlos`() {
        state = state.copy(levelFilter = persistentSetOf(MasteryLevel.NEW, MasteryLevel.LEARNING))
        show()

        listOf("Nueva", "Aprendiendo").forEach { chip(it).assertIsSelected() }
        listOf("En repaso", "Dominada").forEach { chip(it).assertIsNotSelected() }
        listOf("Nueva", "Aprendiendo", "En repaso", "Dominada").forEach {
            chip(it).performScrollTo().assertTouchHeightIsEqualTo(48.dp).performClick()
        }

        assertEquals(MasteryLevel.entries.map { VocabularyEvent.LevelToggled(it) }, events)
    }

    @Test
    fun `sin coincidencias se puede quitar el filtro, y siguen el orden, los chips y Añadir`() {
        state = state.copy(content = VocabularyContent.NoResults, levelFilter = persistentSetOf(MasteryLevel.MASTERED))
        show()

        listOf("Ninguna palabra coincide", "Alemán", "Añadir").forEach { compose.onNodeWithText(it).assertIsDisplayed() }
        compose.onNodeWithContentDescription("Ordenar").assertIsDisplayed()
        chip("Dominada").assertIsSelected()
        compose.onNodeWithText("palabras", substring = true).assertDoesNotExist()

        compose.onNodeWithText("Quitar filtros").assertHeightIsAtLeast(48.dp).performClick()
        assertEquals(listOf<VocabularyEvent>(VocabularyEvent.ClearFiltersClicked), events)
    }

    @Test
    fun `sin palabras no hay orden ni filtros, y mientras carga tampoco`() {
        listOf(VocabularyUiState(german, VocabularyContent.Empty), VocabularyUiState()).forEachIndexed { index, it ->
            state = it
            if (index == 0) show()
            compose.mainClock.autoAdvance = false
            compose.mainClock.advanceTimeBy(100)

            compose.onNodeWithContentDescription("Ordenar").assertDoesNotExist()
            compose.onNodeWithText("Nueva").assertDoesNotExist()
        }
    }

    @Test
    fun `al bajar siguen a la vista el orden y los chips`() {
        show()

        compose.onNode(hasScrollToNodeAction()).performTouchInput { swipeUp() }

        compose.onNodeWithContentDescription("Ordenar").assertIsDisplayed()
        chip("Nueva").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = SHORT)
    fun `en SHORT los chips se ocultan al bajar y vuelven al subir`() {
        show()
        chip("Nueva").assertIsDisplayed()

        compose.onNode(hasScrollToNodeAction()).performTouchInput { swipeUp() }
        chip("Nueva").assertIsNotDisplayed()

        compose.onNode(hasScrollToNodeAction()).performTouchInput { swipeDown(startY = centerY, endY = centerY + 200) }
        chip("Nueva").assertIsDisplayed()
    }

    @Test
    fun `al cambiar el orden o el filtro la lista se ve desde la primera palabra`() {
        show()
        listOf<VocabularyUiState.() -> VocabularyUiState>(
            { copy(sort = WordSort.MOST_FAILED) },
            { copy(levelFilter = persistentSetOf(MasteryLevel.LEARNING)) },
        ).forEach { change ->
            compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("palabra40", substring = true))

            state = state.change()

            compose.onNodeWithText("50 palabras").assertIsDisplayed()
        }
    }

    @Test
    @Config(fontScale = 2f)
    fun `con la fuente al 200 y un idioma largo, Ordenar cabe entero`() {
        state = state.copy(language = LanguageUi("pt", "Portugués (Brasil)"))
        show()

        val search = compose.onNodeWithContentDescription("Buscar").assertIsDisplayed().getUnclippedBoundsInRoot()
        val sort = compose.onNodeWithContentDescription("Ordenar").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue(compose.onNodeWithText("Portugués (Brasil)").getUnclippedBoundsInRoot().right <= search.left)
        assertTrue(search.right <= sort.left)
        assertTrue(sort.right <= 411.dp)
    }

    @Test
    fun `Buscar cambia el idioma y el orden por el campo, con el foco puesto, y los chips siguen`() {
        show()
        compose.onNodeWithContentDescription("Buscar").assertTouchHeightIsEqualTo(48.dp).performClick()
        assertEquals(listOf<VocabularyEvent>(VocabularyEvent.SearchOpened), events)

        state = state.copy(isSearchOpen = true)

        val field =
            compose
                .onNodeWithContentDescription(SEARCH)
                .assertIsDisplayed()
                .assertIsFocused()
                .assertHeightIsAtLeast(52.dp)
        compose.onNodeWithText("Alemán").assertDoesNotExist()
        listOf("Buscar", "Ordenar").forEach { compose.onNodeWithContentDescription(it).assertDoesNotExist() }
        listOf("Nueva", "Añadir", "50 palabras").forEach { compose.onNodeWithText(it).assertIsDisplayed() }

        field.performTextInput("ubu")
        assertEquals("ubu", searchField.text.toString())
        compose.onNodeWithContentDescription("Borrar búsqueda").performClick()
        assertEquals("", searchField.text.toString())
    }

    @Test
    fun `una busqueda que ya estaba abierta no coge el foco`() {
        state = state.copy(isSearchOpen = true)
        show()

        compose.onNodeWithContentDescription(SEARCH).assertIsNotFocused()
    }

    @Test
    fun `sin palabras no se ve la busqueda, aunque este abierta`() {
        state = VocabularyUiState(german, VocabularyContent.Empty, isSearchOpen = true)
        show()

        listOf("Buscar", SEARCH).forEach { compose.onNodeWithContentDescription(it).assertDoesNotExist() }
        compose.onNodeWithText("Alemán").assertIsDisplayed()
    }

    @Test
    fun `al buscar, la lista se ve desde la primera palabra`() {
        state = state.copy(isSearchOpen = true)
        show()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("palabra40", substring = true))

        compose.runOnIdle { searchField.setTextAndPlaceCursorAtEnd("p") }

        compose.onNodeWithText("50 palabras").assertIsDisplayed()
    }

    private fun chip(name: String) = compose.onNodeWithText(name)

    private fun assertSameHeightAsHome(language: String) {
        state = VocabularyUiState(LanguageUi("xx", language), VocabularyContent.Empty)
        var isVocabulary by mutableStateOf(false)
        compose.setContent {
            if (isVocabulary) Screen() else AppTheme { HomeScreen(HomeUiState, SnackbarHostState()) }
        }
        val home = compose.onNodeWithText(HOME_MESSAGE).getUnclippedBoundsInRoot()

        isVocabulary = true

        val vocabulary = compose.onNodeWithText("Aún no tienes palabras en $language").getUnclippedBoundsInRoot()
        assertEquals(home.top.value, vocabulary.top.value, 1f)
        assertEquals(home.bottom.value, vocabulary.bottom.value, 1f)
    }

    private fun wordNode(number: Int) = compose.onNodeWithText("palabra$number, word", substring = true)

    private fun words(count: Int) = VocabularyContent.Words(List(count, ::item).toImmutableList())

    private fun item(number: Int) = WordItemUi("$number", "palabra$number", "word", PartOfSpeech.NOUN, MasteryLevel.LEARNING)

    private fun show() = compose.setContent { Screen() }

    @Composable
    private fun Screen() =
        AppTheme {
            ProvideAppLayout {
                VocabularyScreen(
                    state = state,
                    searchField = searchField,
                    onEvent = events::add,
                    onLanguageClick = { clicks += "idioma" },
                    onAddClick = { clicks += "añadir" },
                    onWordClick = { clicks += "palabra $it" },
                    selectedWordId = selectedWordId,
                    snackbarHostState = remember { SnackbarHostState() },
                )
            }
        }
}
