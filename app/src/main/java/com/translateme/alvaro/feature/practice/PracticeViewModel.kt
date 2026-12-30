package com.translateme.alvaro.feature.practice

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.translateme.alvaro.domain.game.GameConfig
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.domain.practice.ObservePracticeStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

private const val STOP_TIMEOUT_MILLIS = 5_000L

data class PracticeUiState(
    val isLoading: Boolean = true,
    /** Si hay alguna, se ve el aviso. */
    val dueCount: Int = 0,
    /** Si falta alguna, no se puede jugar. */
    val missingWords: Int = 0,
    val modes: ImmutableList<GameModeUi> = persistentListOf(),
)

sealed interface GameModeUi {
    val mode: GameMode

    data class Survival(
        val lives: Int,
    ) : GameModeUi {
        override val mode = GameMode.SURVIVAL
    }

    data class TimeAttack(
        val initialSeconds: Int,
        val bonusSeconds: Int,
    ) : GameModeUi {
        override val mode = GameMode.TIME_ATTACK
    }
}

@HiltViewModel
class PracticeViewModel
    @Inject
    constructor(
        observePracticeStatus: ObservePracticeStatus,
        config: GameConfig,
    ) : ViewModel() {
        private val modes =
            persistentListOf(
                GameModeUi.Survival(config.survivalLives),
                GameModeUi.TimeAttack(
                    initialSeconds = config.timeAttackDuration.seconds.toInt(),
                    bonusSeconds = config.timeAttackBonus.seconds.toInt(),
                ),
            )

        val uiState: StateFlow<PracticeUiState> =
            observePracticeStatus()
                .map { PracticeUiState(isLoading = false, dueCount = it.dueCount, missingWords = it.missingWords, modes = modes) }
                // El error ya está informado: se conserva lo que se veía.
                .catch { }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), PracticeUiState())
    }
