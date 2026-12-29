package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.reportUnexpected
import com.translateme.alvaro.domain.language.LanguageRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** Las palabras de un idioma, con él: al cambiar de idioma nunca se mezclan. */
data class VocabularySnapshot(
    val languageCode: String,
    val words: List<Word>,
)

class ObserveVocabulary
    @Inject
    constructor(
        private val accounts: AccountRepository,
        private val languages: LanguageRepository,
        private val vocabulary: VocabularyRepository,
        private val errorReporter: ErrorReporter,
    ) {
        /** El vocabulario del idioma activo, de la palabra más reciente a la más antigua. Sin idioma activo no emite. */
        @OptIn(ExperimentalCoroutinesApi::class)
        operator fun invoke(): Flow<VocabularySnapshot> =
            accounts
                .observeSession()
                .flatMapLatest { session -> if (session == null) flowOf(null) else observeActive(session.userId) }
                .distinctUntilChanged()
                .flatMapLatest { active -> if (active == null) emptyFlow() else observeSnapshot(active) }
                .reportUnexpected(errorReporter)

        private fun observeActive(userId: String): Flow<ActiveLanguage?> =
            languages.observeActiveLanguage(userId).map { code -> code?.let { ActiveLanguage(userId, it) } }

        private fun observeSnapshot(active: ActiveLanguage): Flow<VocabularySnapshot> =
            vocabulary.observeWords(active.userId, active.code).map { words ->
                VocabularySnapshot(active.code, words.sortedWith(mostRecentFirst))
            }

        private data class ActiveLanguage(
            val userId: String,
            val code: String,
        )

        private companion object {
            val mostRecentFirst = compareByDescending<Word> { it.createdAt }.thenBy { it.id }
        }
    }
