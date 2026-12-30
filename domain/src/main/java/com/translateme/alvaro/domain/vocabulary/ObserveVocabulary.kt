package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.reportUnexpected
import com.translateme.alvaro.domain.language.LanguageRepository
import com.translateme.alvaro.domain.srs.MasteryLevel
import com.translateme.alvaro.domain.srs.SrsConfig
import com.translateme.alvaro.domain.srs.masteryLevel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** Las palabras de un idioma, con él: al cambiar de idioma nunca se mezclan. */
data class VocabularySnapshot(
    val languageCode: String,
    /** Las que se ven, en su orden. */
    val words: List<Word>,
    /** Cuántas tiene el idioma, se vean o no. */
    val totalCount: Int = words.size,
)

class ObserveVocabulary
    @Inject
    constructor(
        private val accounts: AccountRepository,
        private val languages: LanguageRepository,
        private val vocabulary: VocabularyRepository,
        private val srsConfig: SrsConfig,
        private val errorReporter: ErrorReporter,
    ) {
        /** El vocabulario del idioma activo, solo con las palabras de [levels] si hay alguno. Sin idioma activo no emite. */
        operator fun invoke(
            sort: WordSort = WordSort.RECENT,
            levels: Set<MasteryLevel> = emptySet(),
        ): Flow<VocabularySnapshot> =
            observeActiveVocabulary(accounts, languages, vocabulary)
                .map { it.copy(words = it.words.filter { word -> word.isIn(levels) }.sortedWith(sort.comparator())) }
                .reportUnexpected(errorReporter)

        private fun Word.isIn(levels: Set<MasteryLevel>) = levels.isEmpty() || srs.masteryLevel(srsConfig) in levels
    }
