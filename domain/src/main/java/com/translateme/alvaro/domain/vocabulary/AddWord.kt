package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.common.DeviceLocale
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.IdGenerator
import com.translateme.alvaro.domain.common.catchUnexpected
import com.translateme.alvaro.domain.language.LanguageRepository
import com.translateme.alvaro.domain.language.translationLanguage
import kotlinx.coroutines.flow.first
import java.time.Clock
import java.util.Locale
import javax.inject.Inject

class AddWord
    @Inject
    constructor(
        private val accounts: AccountRepository,
        private val languages: LanguageRepository,
        private val vocabulary: VocabularyRepository,
        private val deviceLocale: DeviceLocale,
        private val idGenerator: IdGenerator,
        private val clock: Clock,
        private val errorReporter: ErrorReporter,
    ) {
        /** La guarda como Nueva en el idioma activo, sin los espacios de los extremos, si no está ya. */
        suspend operator fun invoke(
            term: String,
            translation: String,
            partOfSpeech: PartOfSpeech?,
        ): AddWordResult =
            errorReporter.catchUnexpected(onUnexpected = { AddWordResult.Unexpected }) {
                val termProblem = WordRules.validate(term)
                val translationProblem = WordRules.validate(translation)
                if (termProblem == null && translationProblem == null) {
                    save(term, translation, partOfSpeech)
                } else {
                    AddWordResult.Invalid(termProblem, translationProblem)
                }
            }

        private suspend fun save(
            term: String,
            translation: String,
            partOfSpeech: PartOfSpeech?,
        ): AddWordResult {
            val userId = checkNotNull(accounts.observeSession().first()) { "No hay sesión" }.userId
            val word =
                newWord(
                    id = idGenerator.newId(),
                    languageCode = checkNotNull(languages.observeActiveLanguage(userId).first()) { "No hay idioma activo" },
                    term = term,
                    translation = translation,
                    partOfSpeech = partOfSpeech,
                    translationLocale = Locale.forLanguageTag(translationLanguage(deviceLocale.get())),
                    now = clock.instant(),
                )
            val existing = vocabulary.observeWords(userId, word.languageCode).first().find { it.isSameWordAs(word) }
            if (existing != null) return AddWordResult.Duplicate(existing)
            vocabulary.addWord(userId, word)
            return AddWordResult.Saved(word.id)
        }
    }
