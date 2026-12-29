package com.translateme.alvaro.domain.game

import javax.inject.Inject

/** Las reglas de la partida. No guarda nada: el estado, la acción y la hora llegan de fuera. */
class GameEngine
    @Inject
    constructor(
        private val config: GameConfig,
    ) {
        fun start(
            mode: GameMode,
            questions: List<Question>,
            at: Moment,
        ): GameState.Playing = TODO()

        fun reduce(
            state: GameState,
            action: GameAction,
        ): GameState = TODO()
    }
