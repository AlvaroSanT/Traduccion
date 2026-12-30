package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.common.DeviceLocale
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.catchUnexpected
import com.translateme.alvaro.domain.language.translationLanguage
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.util.Locale
import javax.inject.Inject

class UpdateWord
    @Inject
    constructor(
        private val accounts: AccountRepository,
        private val vocabulary: VocabularyRepository,
        private val deviceLocale: DeviceLocale,
        private val clock: Clock,
        private val errorReporter: ErrorReporter,
    ) {
        /**
         * Cambia los textos y el tipo, sin los espacios de los extremos, si no coincide con otra palabra
         * de su idioma. El estado SRS no cambia.
         */
        suspend operator fun invoke(
            id: String,
            term: String,
            translation: String,
            partOfSpeech: PartOfSpeech?,
        ): UpdateWordResult =
            errorReporter.catchUnexpected(onUnexpected = { UpdateWordResult.Unexpected }) {
                val termProblem = WordRules.validate(term)
                val translationProblem = WordRules.validate(translation)
                if (termProblem == null && translationProblem == null) {
                    save(id, term, translation, partOfSpeech)
                } else {
                    UpdateWordResult.Invalid(termProblem, translationProblem)
                }
            }

        private suspend fun save(
            id: String,
            term: String,
            translation: String,
            partOfSpeech: PartOfSpeech?,
        ): UpdateWordResult {
            val userId = checkNotNull(accounts.observeSession().first()) { "No hay sesión" }.userId
            val current = vocabulary.getWord(userId, id) ?: return UpdateWordResult.NotFound
            val edited =
                current.withContent(
                    term = term,
                    translation = translation,
                    partOfSpeech = partOfSpeech,
                    translationLocale = Locale.forLanguageTag(translationLanguage(deviceLocale.get())),
                    now = clock.instant(),
                )
            val words = vocabulary.observeWords(userId, current.languageCode).first()
            val existing = words.find { it.id != id && it.isSameWordAs(edited) }
            return when {
                existing != null -> UpdateWordResult.Duplicate(existing)
                vocabulary.updateWord(userId, edited) -> UpdateWordResult.Saved
                else -> UpdateWordResult.NotFound
            }
        }
    }
