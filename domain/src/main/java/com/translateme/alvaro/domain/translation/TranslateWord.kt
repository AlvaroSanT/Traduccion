package com.translateme.alvaro.domain.translation

import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.common.Connectivity
import com.translateme.alvaro.domain.common.DeviceLocale
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.language.LanguageRepository
import javax.inject.Inject

class TranslateWord
    @Inject
    constructor(
        private val accounts: AccountRepository,
        private val languages: LanguageRepository,
        @param:Online private val online: Translator,
        @param:OnDevice private val onDevice: Translator,
        private val connectivity: Connectivity,
        private val deviceLocale: DeviceLocale,
        private val errorReporter: ErrorReporter,
    ) {
        suspend operator fun invoke(term: String): TranslationResult = TODO()
    }
