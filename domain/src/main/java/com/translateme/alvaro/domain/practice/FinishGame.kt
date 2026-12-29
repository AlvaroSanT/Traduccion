package com.translateme.alvaro.domain.practice

import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.WriteResult
import com.translateme.alvaro.domain.common.catchUnexpected
import com.translateme.alvaro.domain.game.Answer
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.domain.srs.ReviewLog
import com.translateme.alvaro.domain.srs.Scheduler
import com.translateme.alvaro.domain.srs.replay
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import java.time.temporal.ChronoUnit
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
        ): WriteResult =
            errorReporter.catchUnexpected(onUnexpected = { WriteResult.Unexpected }) {
                // Se recalcula con todo el historial: puede haber ya un repaso posterior, de otro dispositivo.
                repository.addReviews(userId, answers.map { it.toReviewLog(mode) }) { word, reviews ->
                    scheduler.replay(word.createdAt, reviews)
                }
                WriteResult.Done
            }

        private fun Answer.toReviewLog(mode: GameMode) =
            ReviewLog(
                id = question.reviewId,
                wordId = question.word.id,
                rating = rating,
                // Las fechas se guardan en milisegundos.
                reviewedAt = answeredAt.truncatedTo(ChronoUnit.MILLIS),
                gameMode = mode,
            )
    }
