package com.translateme.alvaro.domain.practice

import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.common.DefaultDispatcher
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.catchUnexpected
import com.translateme.alvaro.domain.game.Question
import com.translateme.alvaro.domain.game.QuestionFactory
import com.translateme.alvaro.domain.language.LanguageRepository
import com.translateme.alvaro.domain.srs.Scheduler
import com.translateme.alvaro.domain.srs.SrsConfig
import com.translateme.alvaro.domain.srs.buildWordQueue
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.Clock
import javax.inject.Inject

sealed interface StartGameResult {
    data class Ready(
        /** Quien juega: sus repasos se guardan para él aunque la sesión cambie. */
        val userId: String,
        /** Nunca está vacía. */
        val questions: List<Question>,
    ) : StartGameResult

    data object NotEnoughWords : StartGameResult

    data object Unexpected : StartGameResult
}

/** Prepara las preguntas de una partida con el vocabulario del idioma activo. */
class StartGame
    @Inject
    constructor(
        private val accounts: AccountRepository,
        private val languages: LanguageRepository,
        private val vocabulary: VocabularyRepository,
        private val scheduler: Scheduler,
        private val config: SrsConfig,
        private val questionFactory: QuestionFactory,
        private val clock: Clock,
        private val errorReporter: ErrorReporter,
        @param:DefaultDispatcher private val dispatcher: CoroutineDispatcher,
    ) {
        suspend operator fun invoke(): StartGameResult =
            errorReporter.catchUnexpected(onUnexpected = { StartGameResult.Unexpected }) {
                val userId = checkNotNull(accounts.observeSession().first()) { "No hay sesión" }.userId
                val languageCode = checkNotNull(languages.observeActiveLanguage(userId).first()) { "No hay idioma activo" }
                val candidates = vocabulary.getQueueCandidates(userId, languageCode)
                // Con miles de palabras, elegir los distractores tarda: fuera del hilo principal.
                val questions =
                    withContext(dispatcher) {
                        questionFactory.create(buildWordQueue(candidates, scheduler, config, clock.instant()))
                    }
                if (questions.isEmpty()) StartGameResult.NotEnoughWords else StartGameResult.Ready(userId, questions)
            }
    }
