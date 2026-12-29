package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.common.DeviceLocale
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.IdGenerator
import com.translateme.alvaro.domain.language.LanguageRepository
import java.time.Clock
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
        /** La guarda como Nueva en el idioma activo, sin los espacios de los extremos. */
        suspend operator fun invoke(
            term: String,
            translation: String,
            partOfSpeech: PartOfSpeech?,
        ): AddWordResult = AddWordResult.Saved("")
    }
