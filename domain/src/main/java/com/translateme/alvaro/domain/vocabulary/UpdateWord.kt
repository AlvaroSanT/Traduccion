package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.common.DeviceLocale
import com.translateme.alvaro.domain.common.ErrorReporter
import java.time.Clock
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
        suspend operator fun invoke(
            id: String,
            term: String,
            translation: String,
            partOfSpeech: PartOfSpeech?,
        ): UpdateWordResult = UpdateWordResult.Unexpected
    }
