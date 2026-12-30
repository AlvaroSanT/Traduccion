package com.translateme.alvaro.domain.practice

import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.reportUnexpected
import com.translateme.alvaro.domain.game.QuestionFactory
import com.translateme.alvaro.domain.language.LanguageRepository
import com.translateme.alvaro.domain.srs.isPending
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import com.translateme.alvaro.domain.vocabulary.Word
import com.translateme.alvaro.domain.vocabulary.observeActiveVocabulary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.transformLatest
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject

data class PracticeStatus(
    /** Palabras que ya toca repasar. Las nuevas no cuentan. */
    val dueCount: Int,
    /** Traducciones distintas que faltan para poder jugar. */
    val missingWords: Int,
)

class ObservePracticeStatus
    @Inject
    constructor(
        private val accounts: AccountRepository,
        private val languages: LanguageRepository,
        private val vocabulary: VocabularyRepository,
        private val clock: Clock,
        private val errorReporter: ErrorReporter,
    ) {
        /** Lo del idioma activo. Cambia con las palabras y también, solo, cuando vence la siguiente. */
        @OptIn(ExperimentalCoroutinesApi::class)
        operator fun invoke(): Flow<PracticeStatus> =
            observeActiveVocabulary(accounts, languages, vocabulary)
                .transformLatest { snapshot ->
                    while (true) {
                        val now = clock.instant()
                        emit(statusOf(snapshot.words, now))
                        val nextDue =
                            snapshot.words
                                .map { it.srs.due }
                                .filter { it > now }
                                .minOrNull() ?: break
                        // Uno más: `toMillis` quita la fracción y despertaría antes de tiempo.
                        delay(Duration.between(now, nextDue).toMillis() + 1)
                    }
                }.distinctUntilChanged()
                .reportUnexpected(errorReporter)

        private fun statusOf(
            words: List<Word>,
            now: Instant,
        ) = PracticeStatus(
            dueCount = words.count { it.srs.isPending(now) },
            missingWords = (QuestionFactory.OPTIONS - words.distinctBy { it.normalizedTranslation }.size).coerceAtLeast(0),
        )
    }
