package com.translateme.alvaro.feature.vocabulary

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import com.translateme.alvaro.domain.account.FakeAccountRepository
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.language.FakeLanguageRepository
import com.translateme.alvaro.domain.srs.MasteryLevel
import com.translateme.alvaro.domain.srs.SrsConfig
import com.translateme.alvaro.domain.vocabulary.FakeVocabularyRepository
import com.translateme.alvaro.domain.vocabulary.ObserveVocabulary
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import com.translateme.alvaro.domain.vocabulary.newWord
import com.translateme.alvaro.feature.home.HomeScreen
import com.translateme.alvaro.feature.home.HomeUiState
import com.translateme.alvaro.feature.profile.ProfileScreen
import com.translateme.alvaro.feature.profile.ProfileUiState
import com.translateme.alvaro.ui.components.LanguageUi
import com.translateme.alvaro.ui.components.ProvideAppLayout
import com.translateme.alvaro.ui.theme.AppTheme
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.util.Locale

private const val EMPTY = "Aún no tienes palabras en Alemán"
private const val HOME_MESSAGE = "Aquí verás las novedades de tus amigos."
private const val SHORT = "es-rES-w891dp-h411dp-land-hdpi"

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "es-rES-w411dp-h891dp-hdpi")
class VocabularyScreenTest {
    @get:Rule
    val compose = createComposeRule()

    private val german = LanguageUi("de", "Alemán")
    private val clicks = mutableListOf<String>()
    private val events = mutableListOf<VocabularyEvent>()
    private var selectedWordId by mutableStateOf<String?>(null)
    private var state by mutableStateOf(VocabularyUiState(german, words(50)))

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
                ObserveVocabulary(accounts, languages, vocabulary, FakeErrorReporter()),
                SrsConfig(),
                { Locale.forLanguageTag("es") },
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

    private fun words(count: Int) = VocabularyContent.Words(List(count, ::item).toImmutableList())

    private fun item(number: Int) = WordItemUi("$number", "palabra$number", "word", PartOfSpeech.NOUN, MasteryLevel.LEARNING)

    private fun show() = compose.setContent { Screen() }

    @Composable
    private fun Screen() =
        AppTheme {
            ProvideAppLayout {
                VocabularyScreen(
                    state = state,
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
