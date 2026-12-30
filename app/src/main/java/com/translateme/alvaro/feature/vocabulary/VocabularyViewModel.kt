package com.translateme.alvaro.feature.vocabulary

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.translateme.alvaro.domain.common.ApplicationScope
import com.translateme.alvaro.domain.common.WriteResult
import com.translateme.alvaro.domain.language.ModelStatus
import com.translateme.alvaro.domain.language.ObserveActiveLanguage
import com.translateme.alvaro.domain.language.ObserveModelStatus
import com.translateme.alvaro.domain.srs.MasteryLevel
import com.translateme.alvaro.domain.srs.SrsConfig
import com.translateme.alvaro.domain.srs.masteryLevel
import com.translateme.alvaro.domain.vocabulary.ConfirmDeletions
import com.translateme.alvaro.domain.vocabulary.DeleteWord
import com.translateme.alvaro.domain.vocabulary.ObservePendingDeletionCount
import com.translateme.alvaro.domain.vocabulary.ObserveVocabulary
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import com.translateme.alvaro.domain.vocabulary.UndoDeletions
import com.translateme.alvaro.domain.vocabulary.VocabularySnapshot
import com.translateme.alvaro.domain.vocabulary.Word
import com.translateme.alvaro.ui.components.InterfaceLocale
import com.translateme.alvaro.ui.components.LanguageUi
import com.translateme.alvaro.ui.components.languageUi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

private const val STOP_TIMEOUT_MILLIS = 5_000L

data class VocabularyUiState(
    /** `null` hasta que se conoce, con [VocabularyContent.Loading]. */
    val language: LanguageUi? = null,
    val content: VocabularyContent = VocabularyContent.Loading,
    /** Con alguno se ve el aviso para deshacerlos. */
    val pendingDeletionCount: Int = 0,
    val errorMessage: VocabularyError? = null,
    /** El de [language]. `null` hasta que se conoce, o si faltan modelos y nadie los ha pedido. */
    val modelStatus: ModelStatus? = null,
)

sealed interface VocabularyContent {
    data object Loading : VocabularyContent

    /** El idioma no tiene palabras. */
    data object Empty : VocabularyContent

    data class Words(
        val items: ImmutableList<WordItemUi>,
    ) : VocabularyContent
}

data class WordItemUi(
    val id: String,
    val term: String,
    val translation: String,
    val partOfSpeech: PartOfSpeech?,
    val masteryLevel: MasteryLevel,
)

enum class VocabularyError { UNEXPECTED }

sealed interface VocabularyEvent {
    /** También es la acción "Borrar" de TalkBack. */
    data class WordSwiped(
        val id: String,
    ) : VocabularyEvent

    data object UndoDeletionClicked : VocabularyEvent

    /** El aviso se ha ido sin deshacer: el borrado es definitivo. */
    data object DeletionSnackbarDismissed : VocabularyEvent

    data object ErrorConsumed : VocabularyEvent
}

@HiltViewModel
class VocabularyViewModel
    @Inject
    constructor(
        observeVocabulary: ObserveVocabulary,
        observeActiveLanguage: ObserveActiveLanguage,
        observeModelStatus: ObserveModelStatus,
        observePendingDeletionCount: ObservePendingDeletionCount,
        private val deleteWord: DeleteWord,
        private val undoDeletions: UndoDeletions,
        private val confirmDeletions: ConfirmDeletions,
        private val srsConfig: SrsConfig,
        private val interfaceLocale: InterfaceLocale,
        @param:ApplicationScope private val applicationScope: CoroutineScope,
    ) : ViewModel() {
        private val errorMessage = MutableStateFlow<VocabularyError?>(null)

        // Si falla, ya está informado: sin aviso no se puede deshacer, pero la lista se sigue viendo.
        private val pendingDeletionCount = observePendingDeletionCount().catch { emit(0) }.conflate()

        // Si falla, ya está informado: solo se deja de ver el indicador. La lista no espera a conocerlo.
        @OptIn(ExperimentalCoroutinesApi::class)
        private val modelStatus =
            observeActiveLanguage()
                .flatMapLatest { code -> if (code == null) flowOf(null) else observeModelStatus(code).onStart { emit(null) } }
                .catch { emit(null) }
                .conflate()

        val uiState: StateFlow<VocabularyUiState> =
            observeVocabulary()
                .map { it.toUiState() }
                // El error ya está informado: se avisa y se conserva lo que se veía.
                .catch { errorMessage.value = VocabularyError.UNEXPECTED }
                // `catch` deja pasar el error si llega mientras `combine` tiene la emisión en espera: así nunca espera.
                .conflate()
                // Para que el aviso salga aunque falle antes de la primera lista.
                .onStart { emit(lastState()) }
                .combine(pendingDeletionCount) { state, count -> state.copy(pendingDeletionCount = count) }
                .combine(modelStatus) { state, status -> state.copy(modelStatus = status) }
                .combine(errorMessage) { state, error -> state.copy(errorMessage = error) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), VocabularyUiState())

        fun onEvent(event: VocabularyEvent) =
            when (event) {
                is VocabularyEvent.WordSwiped -> write { deleteWord(event.id) }
                VocabularyEvent.UndoDeletionClicked -> write { undoDeletions() }
                VocabularyEvent.DeletionSnackbarDismissed -> confirm()
                VocabularyEvent.ErrorConsumed -> errorMessage.value = null
            }

        private fun write(action: suspend () -> WriteResult) {
            viewModelScope.launch { if (action() == WriteResult.Unexpected) errorMessage.value = VocabularyError.UNEXPECTED }
        }

        /** Si falla no se avisa: las palabras siguen ocultas y se borrarán al salir o en el próximo arranque. */
        private fun confirm() {
            applicationScope.launch { confirmDeletions() }
        }

        private fun lastState() = uiState.value

        private fun VocabularySnapshot.toUiState() =
            VocabularyUiState(
                language = languageUi(languageCode, interfaceLocale.get()),
                content =
                    if (words.isEmpty()) {
                        VocabularyContent.Empty
                    } else {
                        VocabularyContent.Words(words.map { it.toItem() }.toImmutableList())
                    },
            )

        private fun Word.toItem() = WordItemUi(id, term, translation, partOfSpeech, srs.masteryLevel(srsConfig))
    }
