package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.common.DeviceLocale
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.normalizeForSearch
import com.translateme.alvaro.domain.common.normalizeTranslation
import com.translateme.alvaro.domain.common.reportUnexpected
import com.translateme.alvaro.domain.language.LanguageRepository
import com.translateme.alvaro.domain.language.translationLanguage
import com.translateme.alvaro.domain.srs.MasteryLevel
import com.translateme.alvaro.domain.srs.SrsConfig
import com.translateme.alvaro.domain.srs.masteryLevel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.Locale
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
        private val deviceLocale: DeviceLocale,
        private val srsConfig: SrsConfig,
        private val errorReporter: ErrorReporter,
    ) {
        /**
         * El vocabulario del idioma activo, solo con las palabras de [levels] si hay alguno y que contengan [query], en el
         * término o en la traducción, sin distinguir mayúsculas ni acentos. Sin idioma activo no emite.
         */
        operator fun invoke(
            sort: WordSort = WordSort.RECENT,
            levels: Set<MasteryLevel> = emptySet(),
            query: String = "",
        ): Flow<VocabularySnapshot> =
            observeMatches(query)
                .map { it.copy(words = it.words.filter { word -> word.isIn(levels) }.sortedWith(sort.comparator())) }
                .reportUnexpected(errorReporter)

        private fun observeMatches(query: String): Flow<VocabularySnapshot> {
            if (query.isBlank()) return observeActiveVocabulary(accounts, languages, vocabulary)
            val translation = normalizeTranslation(query, Locale.forLanguageTag(translationLanguage(deviceLocale.get())))
            return observeActiveVocabulary(accounts, languages) { userId, languageCode ->
                val term = normalizeForSearch(query, Locale.forLanguageTag(languageCode))
                vocabulary.searchWords(userId, languageCode, term, translation).map {
                    VocabularySnapshot(languageCode, it.words, it.totalCount)
                }
            }
        }

        private fun Word.isIn(levels: Set<MasteryLevel>) = levels.isEmpty() || srs.masteryLevel(srsConfig) in levels
    }
