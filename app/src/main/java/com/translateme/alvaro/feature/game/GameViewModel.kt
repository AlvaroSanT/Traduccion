package com.translateme.alvaro.feature.game

import androidx.lifecycle.SavedStateHandle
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
import com.translateme.alvaro.domain.game.GameSummary
import com.translateme.alvaro.domain.game.Moment
import com.translateme.alvaro.domain.game.summary
import com.translateme.alvaro.domain.practice.FinishGame
import com.translateme.alvaro.domain.practice.ObservePracticeStatus
import com.translateme.alvaro.domain.practice.StartGame
import com.translateme.alvaro.domain.practice.StartGameResult
import com.translateme.alvaro.domain.srs.Rating
import com.translateme.alvaro.domain.vocabulary.GetWord
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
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
        val isSurrenderDialogVisible: Boolean = false,
    ) : GameUiState

    /** El resumen. */
    data class Finished(
        val summary: GameSummaryUi,
        /** `false` si ya no hay palabras suficientes. */
        val canPlayAgain: Boolean,
        /** Los repasos no se han guardado. Mientras se reintenta es `false`. */
        val saveFailed: Boolean = false,
    ) : GameUiState

    /** No hay partida: la `Route` vuelve a Práctica y, si hace falta, avisa. */
    data class Aborted(
        val reason: AbortReason,
    ) : GameUiState
}

enum class AbortReason {
    /** El sistema ha matado el proceso con una partida sin guardar. */
    INTERRUPTED,

    /** El sistema ha matado el proceso en el resumen: no se ha perdido nada, así que no hay aviso. */
    SUMMARY_CLOSED,
    NOT_ENOUGH_WORDS,
    UNEXPECTED,
}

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
    /** Lo que ha sumado el acierto, o `null` si no ha sumado tiempo. */
    val bonusSeconds: Int? = null,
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

    /** La bandera o atrás. */
    data object SurrenderClicked : GameEvent

    data object SurrenderConfirmed : GameEvent

    data object SurrenderDismissed : GameEvent

    data object PlayAgainClicked : GameEvent

    data object RetrySaveClicked : GameEvent

    /** La app vuelve de segundo plano, donde el tiempo ha seguido corriendo. */
    data object ReturnedToForeground : GameEvent
}

/** `true` con una partida sin guardar y `false` cuando ya se ha guardado. Falta hasta la primera pregunta. */
private const val HAS_UNSAVED_GAME = "hasUnsavedGame"

/** La primera palabra de la partida y cuándo empezó, en milisegundos. */
private const val FIRST_WORD_ID = "firstWordId"
private const val STARTED_AT = "startedAt"

@HiltViewModel(assistedFactory = GameViewModel.Factory::class)
class GameViewModel
    @AssistedInject
    constructor(
        @Assisted private val mode: GameMode,
        private val startGame: StartGame,
        private val finishGame: FinishGame,
        private val observePracticeStatus: ObservePracticeStatus,
        private val getWord: GetWord,
        private val engine: GameEngine,
        private val config: GameConfig,
        private val clock: Clock,
        private val monotonicClock: MonotonicClock,
        @param:ApplicationScope private val applicationScope: CoroutineScope,
        private val savedState: SavedStateHandle,
    ) : ViewModel() {
        /** `null` hasta que están las preguntas. */
        private val game = MutableStateFlow<GameState?>(null)
        private val _uiState = MutableStateFlow<GameUiState>(GameUiState.Loading)
        val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

        /** Sin búfer: solo se atiende un toque mientras se espera. */
        private val saveRetries = Channel<Unit>(Channel.RENDEZVOUS)

        /** Avisa a la espera en curso de que calcule otra vez lo que falta. */
        private val clockChecks = Channel<Unit>(Channel.CONFLATED)

        /** Sigue en marcha durante el resumen. */
        private var gameJob: Job =
            // La marca solo está si el sistema ha matado el proceso: la partida no se recupera.
            if (HAS_UNSAVED_GAME in savedState) closeRestoredGame() else launchGame()

        fun onEvent(event: GameEvent) {
            when (event) {
                is GameEvent.OptionSelected -> reduce(GameAction.Answered(event.questionNumber, event.index, moment()))
                GameEvent.SurrenderClicked -> showSurrenderDialog(game.value?.canSurrender == true)
                GameEvent.SurrenderConfirmed -> surrender()
                GameEvent.SurrenderDismissed -> showSurrenderDialog(false)
                GameEvent.PlayAgainClicked -> playAgain()
                GameEvent.RetrySaveClicked -> saveRetries.trySend(Unit)
                GameEvent.ReturnedToForeground -> checkClock()
            }
        }

        private fun closeRestoredGame(): Job =
            viewModelScope.launch {
                val isLost = savedState.get<Boolean>(HAS_UNSAVED_GAME) == true && !wasSavedInBackground()
                _uiState.value = GameUiState.Aborted(if (isLost) AbortReason.INTERRUPTED else AbortReason.SUMMARY_CLOSED)
            }

        /** Si la partida acaba en segundo plano, la marca ya no se puede quitar: lo dice el último repaso de su primera palabra. */
        private suspend fun wasSavedInBackground(): Boolean {
            val wordId = savedState.get<String>(FIRST_WORD_ID) ?: return false
            val startedAt = savedState.get<Long>(STARTED_AT) ?: return false
            val lastReviewAt = getWord(wordId)?.srs?.lastReviewAt ?: return false
            return lastReviewAt.toEpochMilli() >= startedAt
        }

        private fun launchGame(): Job =
            viewModelScope.launch {
                when (val result = startGame()) {
                    is StartGameResult.Ready -> play(result)
                    StartGameResult.NotEnoughWords -> _uiState.value = GameUiState.Aborted(AbortReason.NOT_ENOUGH_WORDS)
                    StartGameResult.Unexpected -> _uiState.value = GameUiState.Aborted(AbortReason.UNEXPECTED)
                }
            }

        private fun playAgain() {
            // Un segundo toque ya no encuentra el resumen.
            if ((_uiState.value as? GameUiState.Finished)?.canPlayAgain != true) return
            gameJob.cancel()
            _uiState.value = GameUiState.Loading
            gameJob = launchGame()
        }

        private fun showSurrenderDialog(isVisible: Boolean) =
            _uiState.update { if (it is GameUiState.Playing) it.copy(isSurrenderDialogVisible = isVisible) else it }

        private fun surrender() {
            // Mientras se guarda se sigue viendo la partida.
            showSurrenderDialog(false)
            // Primero, el reloj: si ya se había acabado el tiempo, la pregunta cuenta como fallo.
            reduce(GameAction.ClockChecked(moment()))
            reduce(GameAction.Surrendered)
        }

        private fun checkClock() {
            reduce(GameAction.ClockChecked(moment()))
            clockChecks.trySend(Unit)
        }

        /** `false` si la partida ya se ha decidido, aunque se siga viendo el resultado. */
        private val GameState.canSurrender get() = this is GameState.Playing && feedback?.endReason == null

        /** Muestra cada estado y espera a lo que lo cambia solo. Si antes se responde, la espera se cancela. */
        private suspend fun play(start: StartGameResult.Ready) {
            val startedAt = moment()
            savedState[FIRST_WORD_ID] =
                start.questions
                    .first()
                    .word.id
            savedState[STARTED_AT] = startedAt.instant.toEpochMilli()
            savedState[HAS_UNSAVED_GAME] = true
            game.value = engine.start(mode, start.questions, startedAt)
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
                        finish(start.userId, state)
                    }
                }
            }
        }

        /** Guarda los repasos y muestra el resumen. No termina: atiende los reintentos y mira si se puede volver a jugar. */
        private suspend fun finish(
            userId: String,
            finished: GameState.Finished,
        ) = coroutineScope {
            // Mientras se guarda se sigue viendo la última respuesta.
            val saveFailed = !save(userId, finished)
            // Hasta que se sepa, se puede: acaba de jugar, y si no hay palabras `StartGame` lo dirá.
            _uiState.value = GameUiState.Finished(finished.summary(userId).toUi(), canPlayAgain = true, saveFailed)
            launch {
                observePracticeStatus()
                    // El error ya está informado: se conserva lo que se veía.
                    .catch { }
                    .collect { status -> updateSummary { it.copy(canPlayAgain = status.missingWords == 0) } }
            }
            for (retry in saveRetries) {
                updateSummary { it.copy(saveFailed = false) }
                val failedAgain = !save(userId, finished)
                updateSummary { it.copy(saveFailed = failedAgain) }
            }
        }

        /** Si se cierra la pantalla, el guardado no se corta. */
        private suspend fun save(
            userId: String,
            finished: GameState.Finished,
        ): Boolean {
            val isSaved = applicationScope.async { finishGame(userId, mode, finished.answers) }.await() == WriteResult.Done
            if (isSaved) savedState[HAS_UNSAVED_GAME] = false
            return isSaved
        }

        private fun updateSummary(change: (GameUiState.Finished) -> GameUiState.Finished) =
            _uiState.update { if (it is GameUiState.Finished) change(it) else it }

        private fun GameSummary.toUi() = GameSummaryUi(mode, correct.toImmutableList(), failed.toImmutableList(), isVocabularyCompleted)

        private fun reduce(action: GameAction) = game.update { state -> state?.let { engine.reduce(it, action) } }

        private fun moment() = Moment(monotonicClock.elapsedMillis(), clock.instant())

        /** Una espera no cuenta el tiempo con el dispositivo en reposo: al volver a la app y al acabar se comprueba. */
        private suspend fun delayUntil(elapsed: Long) {
            while (true) {
                val left = elapsed - monotonicClock.elapsedMillis()
                if (left <= 0) return
                withTimeoutOrNull(left) { clockChecks.receive() }
            }
        }

        private fun GameState.Playing.toUiState(): GameUiState.Playing {
            val question = questions[index]
            return GameUiState.Playing(
                question = QuestionUi(question.number, question.word.term, question.word.languageCode, question.options.toImmutableList()),
                status = status(),
                score = answers.count { it.rating == Rating.GOOD },
                feedback =
                    feedback?.let {
                        FeedbackUi(
                            question.correctIndex,
                            it.selectedIndex,
                            bonusSeconds(
                                isCorrect =
                                    it.selectedIndex == question.correctIndex,
                            ),
                        )
                    },
                // Sigue abierto al cambiar de pregunta, y se cierra al acabarse el tiempo.
                isSurrenderDialogVisible = canSurrender && (_uiState.value as? GameUiState.Playing)?.isSurrenderDialogVisible == true,
            )
        }

        private fun bonusSeconds(isCorrect: Boolean): Int? =
            if (isCorrect && mode == GameMode.TIME_ATTACK) config.timeAttackBonus.seconds.toInt() else null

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
