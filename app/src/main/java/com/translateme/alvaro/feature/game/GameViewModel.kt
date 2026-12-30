package com.translateme.alvaro.feature.game

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.translateme.alvaro.domain.common.ApplicationScope
import com.translateme.alvaro.domain.common.MonotonicClock
import com.translateme.alvaro.domain.common.WriteResult
import com.translateme.alvaro.domain.game.EngineClock
import com.translateme.alvaro.domain.game.GameAction
import com.translateme.alvaro.domain.game.GameConfig
import com.translateme.alvaro.domain.game.GameEngine
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.domain.game.GameState
import com.translateme.alvaro.domain.game.Moment
import com.translateme.alvaro.domain.practice.FinishGame
import com.translateme.alvaro.domain.practice.StartGame
import com.translateme.alvaro.domain.practice.StartGameResult
import com.translateme.alvaro.domain.srs.Rating
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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
        startGame: StartGame,
        private val finishGame: FinishGame,
        private val engine: GameEngine,
        private val config: GameConfig,
        private val clock: Clock,
        private val monotonicClock: MonotonicClock,
        @param:ApplicationScope private val applicationScope: CoroutineScope,
    ) : ViewModel() {
        /** `null` hasta que están las preguntas. */
        private val game = MutableStateFlow<GameState?>(null)
        private val _uiState = MutableStateFlow<GameUiState>(GameUiState.Loading)
        val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

        init {
            viewModelScope.launch {
                when (val result = startGame()) {
                    is StartGameResult.Ready -> play(result)
                    StartGameResult.NotEnoughWords -> _uiState.value = GameUiState.Aborted(AbortReason.NOT_ENOUGH_WORDS)
                    StartGameResult.Unexpected -> _uiState.value = GameUiState.Aborted(AbortReason.UNEXPECTED)
                }
            }
        }

        fun onEvent(event: GameEvent) =
            when (event) {
                is GameEvent.OptionSelected -> reduce(GameAction.Answered(event.questionNumber, event.index, moment()))

                // Rendirse llega con US-85.
                GameEvent.SurrenderClicked -> Unit
            }

        /** Muestra cada estado y espera a lo que lo cambia solo. Si antes se responde, la espera se cancela. */
        private suspend fun play(start: StartGameResult.Ready) {
            game.value = engine.start(mode, start.questions, moment())
            game.filterNotNull().collectLatest { state ->
                when (state) {
                    is GameState.Playing -> {
                        _uiState.value = state.toUiState()
                        val feedback = state.feedback
                        val clock = state.clock
                        if (feedback != null) {
                            delayUntil(feedback.endsAt)
                            reduce(GameAction.FeedbackEnded(moment()))
                        } else if (clock is EngineClock.Running) {
                            delayUntil(clock.deadline)
                            reduce(GameAction.ClockChecked(moment()))
                        }
                    }

                    is GameState.Finished -> {
                        // Se sigue viendo la última respuesta. Si se cierra la pantalla, el guardado no se corta.
                        val saving = applicationScope.async { finishGame(start.userId, mode, state.answers) }
                        _uiState.value = GameUiState.Finished(saveFailed = saving.await() == WriteResult.Unexpected)
                    }
                }
            }
        }

        private fun reduce(action: GameAction) = game.update { state -> state?.let { engine.reduce(it, action) } }

        private fun moment() = Moment(monotonicClock.elapsedMillis(), clock.instant())

        /** `delay` no cuenta el tiempo con el dispositivo en reposo: al despertar se comprueba. */
        private suspend fun delayUntil(elapsed: Long) {
            while (true) {
                val left = elapsed - monotonicClock.elapsedMillis()
                if (left <= 0) return
                delay(left)
            }
        }

        private fun GameState.Playing.toUiState(): GameUiState.Playing {
            val question = questions[index]
            return GameUiState.Playing(
                question = QuestionUi(question.number, question.word.term, question.word.languageCode, question.options.toImmutableList()),
                status = status(),
                score = answers.count { it.rating == Rating.GOOD },
                feedback = feedback?.let { FeedbackUi(question.correctIndex, it.selectedIndex) },
            )
        }

        private fun GameState.Playing.status(): GameStatusUi =
            when (mode) {
                GameMode.SURVIVAL -> GameStatusUi.Lives(checkNotNull(lives), config.survivalLives)
                GameMode.TIME_ATTACK -> GameStatusUi.Time(checkNotNull(clock).toUi(), config.timeAttackDuration.toMillis())
            }

        private fun EngineClock.toUi(): GameClock =
            when (this) {
                is EngineClock.Running -> GameClock.Running(deadline)
                is EngineClock.Paused -> GameClock.Paused(remaining)
            }

        @AssistedFactory
        interface Factory {
            fun create(mode: GameMode): GameViewModel
        }
    }
