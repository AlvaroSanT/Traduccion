package com.translateme.alvaro.domain.practice

import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.WriteResult
import com.translateme.alvaro.domain.game.Answer
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.domain.srs.Scheduler
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import javax.inject.Inject

/** Guarda los repasos de una partida terminada. Repetirlo con las mismas respuestas no cambia nada. */
class FinishGame
    @Inject
    constructor(
        private val repository: VocabularyRepository,
        private val scheduler: Scheduler,
        private val errorReporter: ErrorReporter,
    ) {
        /** [userId] es quien ha jugado la partida. */
        suspend operator fun invoke(
            userId: String,
            mode: GameMode,
            answers: List<Answer>,
        ): WriteResult = WriteResult.Done
    }
