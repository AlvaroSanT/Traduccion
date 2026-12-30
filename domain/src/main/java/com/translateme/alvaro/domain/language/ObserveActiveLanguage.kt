package com.translateme.alvaro.domain.language

import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.reportUnexpected
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject

class ObserveActiveLanguage
    @Inject
    constructor(
        private val accounts: AccountRepository,
        private val languages: LanguageRepository,
        private val errorReporter: ErrorReporter,
    ) {
        /** El código del idioma activo del usuario de la sesión. `null` sin sesión o sin idioma activo. */
        @OptIn(ExperimentalCoroutinesApi::class)
        operator fun invoke(): Flow<String?> =
            accounts
                .observeSession()
                .flatMapLatest { if (it == null) flowOf(null) else languages.observeActiveLanguage(it.userId) }
                .reportUnexpected(errorReporter)
    }
