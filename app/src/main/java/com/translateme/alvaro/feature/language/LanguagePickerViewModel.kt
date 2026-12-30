package com.translateme.alvaro.feature.language

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.translateme.alvaro.domain.common.ApplicationScope
import com.translateme.alvaro.domain.common.normalizeForSearch
import com.translateme.alvaro.domain.language.GetAvailableLanguages
import com.translateme.alvaro.domain.language.ModelStatus
import com.translateme.alvaro.domain.language.ObserveModelStatus
import com.translateme.alvaro.domain.language.ObserveStudyLanguages
import com.translateme.alvaro.domain.language.RetryModelDownload
import com.translateme.alvaro.domain.language.SelectLanguageResult
import com.translateme.alvaro.domain.language.SelectStudyLanguage
import com.translateme.alvaro.domain.language.StudyLanguage
import com.translateme.alvaro.ui.components.InterfaceLocale
import com.translateme.alvaro.ui.components.LanguageUi
import com.translateme.alvaro.ui.components.languageUi
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.Collator
import java.util.Locale

private const val STOP_TIMEOUT_MILLIS = 5_000L

data class StudyLanguageUi(
    val language: LanguageUi,
    val wordCount: Int,
    val isActive: Boolean,
    /** `null` hasta que se conoce, o si faltan modelos y nadie los ha pedido. */
    val modelStatus: ModelStatus? = null,
)

/** De cada sección, los que coinciden con la búsqueda. Hasta conocer los idiomas del usuario, ninguno. */
data class LanguagePickerUiState(
    val isFirstTime: Boolean,
    /** La primera vez no hay. */
    val myLanguages: ImmutableList<StudyLanguageUi> = persistentListOf(),
    /** Todos menos los de [myLanguages]. */
    val allLanguages: ImmutableList<LanguageUi> = persistentListOf(),
    val hasNoResults: Boolean = false,
    /** Ya se ha elegido: la pantalla se cierra. */
    val isFinished: Boolean = false,
    val showUnexpectedError: Boolean = false,
)

sealed interface LanguagePickerEvent {
    data class LanguageSelected(
        val code: String,
    ) : LanguagePickerEvent

    data class RetryDownloadClicked(
        val code: String,
    ) : LanguagePickerEvent

    data object FinishConsumed : LanguagePickerEvent

    data object UnexpectedErrorConsumed : LanguagePickerEvent
}

/** Avisa de que ha empezado a descargarse un idioma. Se ve en Vocabulario, cuando esta pantalla ya se ha ido. */
fun interface DownloadNotice {
    fun show(
        language: LanguageUi,
        megabytes: Int,
    )
}

@HiltViewModel(assistedFactory = LanguagePickerViewModel.Factory::class)
class LanguagePickerViewModel
    @AssistedInject
    constructor(
        @Assisted private val isFirstTime: Boolean,
        private val observeStudyLanguages: ObserveStudyLanguages,
        private val observeModelStatus: ObserveModelStatus,
        private val getAvailableLanguages: GetAvailableLanguages,
        private val selectStudyLanguage: SelectStudyLanguage,
        private val retryModelDownload: RetryModelDownload,
        private val interfaceLocale: InterfaceLocale,
        private val downloadNotice: DownloadNotice,
        @param:ApplicationScope private val applicationScope: CoroutineScope,
    ) : ViewModel() {
        @AssistedFactory
        interface Factory {
            fun create(isFirstTime: Boolean): LanguagePickerViewModel
        }

        val searchField = TextFieldState()
        private val showUnexpectedError = MutableStateFlow(false)
        private val isFinished = MutableStateFlow(false)
        private var isSelecting = false

        val uiState: StateFlow<LanguagePickerUiState> =
            flow {
                // Se leen al volver a la pantalla, por si ha cambiado el idioma del dispositivo.
                val locale = interfaceLocale.get()
                val query = snapshotFlow { searchField.text.toString() }
                emitAll(
                    combine(sections(locale), query) { sections, text -> sections?.toUiState(text, locale) ?: uiState.value }
                        .combine(isFinished) { state, finished -> state.copy(isFinished = finished) }
                        .combine(showUnexpectedError) { state, showError -> state.copy(showUnexpectedError = showError) },
                )
            }.stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialState(),
            )

        fun onEvent(event: LanguagePickerEvent) {
            when (event) {
                is LanguagePickerEvent.LanguageSelected -> select(event.code)
                is LanguagePickerEvent.RetryDownloadClicked -> viewModelScope.launch { retryModelDownload(event.code) }
                LanguagePickerEvent.FinishConsumed -> isFinished.value = false
                LanguagePickerEvent.UnexpectedErrorConsumed -> showUnexpectedError.value = false
            }
        }

        private fun select(code: String) {
            if (isSelecting) return
            isSelecting = true
            showUnexpectedError.value = false
            viewModelScope.launch {
                // La primera vez, la pantalla se va en cuanto hay idioma activo: la descarga y su aviso no pueden irse con ella.
                when (applicationScope.async { selectAndNotify(code) }.await()) {
                    // Se siguen ignorando los toques mientras la pantalla se va.
                    is SelectLanguageResult.Selected -> {
                        isFinished.value = true
                    }

                    SelectLanguageResult.Unexpected -> {
                        isSelecting = false
                        showUnexpectedError.value = true
                    }
                }
            }
        }

        private suspend fun selectAndNotify(code: String): SelectLanguageResult {
            val result = selectStudyLanguage(code)
            val megabytes = (result as? SelectLanguageResult.Selected)?.downloadMegabytes
            if (megabytes != null) downloadNotice.show(languageUi(code, interfaceLocale.get()), megabytes)
            return result
        }

        private fun initialState(): LanguagePickerUiState {
            val locale = interfaceLocale.get()
            return if (isFirstTime) sections(emptyList(), locale).toUiState(query = "", locale) else LanguagePickerUiState(isFirstTime)
        }

        /** Empieza con `null`: hasta conocer los idiomas del usuario se conserva lo que se veía. */
        @OptIn(ExperimentalCoroutinesApi::class)
        private fun sections(locale: Locale): Flow<Sections?> =
            if (isFirstTime) {
                flowOf(sections(emptyList(), locale))
            } else {
                observeStudyLanguages()
                    .flatMapLatest { languages -> modelStatuses(languages).map<_, Sections?> { sections(languages, locale, it) } }
                    // El error ya está informado: se avisa y se conserva lo que se veía.
                    .catch { showUnexpectedError.value = true }
                    // `catch` deja pasar el error si llega mientras `combine` tiene la emisión en espera: así nunca espera.
                    .conflate()
                    .onStart { emit(null) }
            }

        /** Por código. Los idiomas se ven sin esperar a conocerlos y, si no se pueden leer, también. */
        private fun modelStatuses(languages: List<StudyLanguage>): Flow<Map<String, ModelStatus?>> =
            if (languages.isEmpty()) {
                flowOf(emptyMap())
            } else {
                combine(
                    languages.map { language ->
                        observeModelStatus(language.code)
                            .onStart { emit(null) }
                            .catch { emit(null) }
                            // Por lo mismo que en `sections`.
                            .conflate()
                            .map { language.code to it }
                    },
                ) { it.toMap() }
            }

        private fun sections(
            studyLanguages: List<StudyLanguage>,
            locale: Locale,
            modelStatuses: Map<String, ModelStatus?> = emptyMap(),
        ): Sections {
            val byName = compareBy<LanguageUi, String>(Collator.getInstance(locale)) { it.displayName }
            val others = getAvailableLanguages() - studyLanguages.map { it.code }.toSet()
            return Sections(
                mine =
                    studyLanguages
                        .map { StudyLanguageUi(languageUi(it.code, locale), it.wordCount, it.isActive, modelStatuses[it.code]) }
                        .sortedWith(compareBy(byName) { it.language }),
                others = others.map { languageUi(it, locale) }.sortedWith(byName),
            )
        }

        private fun Sections.toUiState(
            query: String,
            locale: Locale,
        ): LanguagePickerUiState {
            val normalizedQuery = normalizeForSearch(query, locale)

            fun LanguageUi.matches() = normalizedQuery in normalizeForSearch(displayName, locale)
            val myMatches = mine.filter { it.language.matches() }.toImmutableList()
            val otherMatches = others.filter { it.matches() }.toImmutableList()
            return LanguagePickerUiState(isFirstTime, myMatches, otherMatches, myMatches.isEmpty() && otherMatches.isEmpty())
        }

        /** Las dos secciones enteras, en orden alfabético. */
        private class Sections(
            val mine: List<StudyLanguageUi>,
            val others: List<LanguageUi>,
        )
    }
