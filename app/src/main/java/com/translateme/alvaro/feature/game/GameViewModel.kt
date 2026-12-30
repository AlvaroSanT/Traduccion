package com.translateme.alvaro.feature.game

import androidx.lifecycle.ViewModel
import com.translateme.alvaro.domain.common.ApplicationScope
import com.translateme.alvaro.domain.common.MonotonicClock
import com.translateme.alvaro.domain.game.GameConfig
import com.translateme.alvaro.domain.game.GameEngine
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.domain.practice.FinishGame
import com.translateme.alvaro.domain.practice.StartGame
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Clock

sealed interface GameUiState {
    data object Loading : GameUiState

    data class Playing(
        val question: QuestionUi,
        val status: GameStatusUi,
        /** Aciertos. */
        val score: Int,
        /** No nulo: las opciones están bloqueadas. */
        val feedback: FeedbackUi? = null,
    ) : GameUiState

    /** Los repasos ya se han guardado, o no se ha podido. El resumen llega con US-86: hasta entonces, la `Route` cierra la partida. */
    data class Finished(
        val saveFailed: Boolean,
    ) : GameUiState

    /** No hay partida: la `Route` vuelve a Práctica con un aviso. */
    data class Aborted(
        val reason: AbortReason,
    ) : GameUiState
}

enum class AbortReason { NOT_ENOUGH_WORDS, UNEXPECTED }

data class QuestionUi(
    val number: Int,
    val term: String,
    /** El idioma de [term]. */
    val languageCode: String,
    /** Siempre 4. */
    val options: ImmutableList<String>,
)

data class FeedbackUi(
    val correctIndex: Int,
    /** `null` si se ha acabado el tiempo. */
    val selectedIndex: Int?,
)

/** El marcador del modo. */
sealed interface GameStatusUi {
    data class Lives(
        val remaining: Int,
        val total: Int,
    ) : GameStatusUi

    data class Time(
        val clock: GameClock,
        /** Con este tiempo o más, la barra está llena. */
        val barMaxMillis: Long,
    ) : GameStatusUi
}

/** No lleva el tiempo que queda en cada momento: lo calcula la UI. */
sealed interface GameClock {
    data class Running(
        val deadlineElapsedRealtime: Long,
    ) : GameClock

    data class Paused(
        val remainingMillis: Long,
    ) : GameClock
}

sealed interface GameEvent {
    data class OptionSelected(
        val questionNumber: Int,
        val index: Int,
    ) : GameEvent

    data object SurrenderClicked : GameEvent
}

@HiltViewModel(assistedFactory = GameViewModel.Factory::class)
class GameViewModel
    @AssistedInject
    constructor(
        @Assisted private val mode: GameMode,
        private val startGame: StartGame,
        private val finishGame: FinishGame,
        private val engine: GameEngine,
        private val config: GameConfig,
        private val clock: Clock,
        private val monotonicClock: MonotonicClock,
        @param:ApplicationScope private val applicationScope: CoroutineScope,
    ) : ViewModel() {
        private val _uiState = MutableStateFlow<GameUiState>(GameUiState.Loading)
        val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

        fun onEvent(event: GameEvent) = Unit

        @AssistedFactory
        interface Factory {
            fun create(mode: GameMode): GameViewModel
        }
    }
