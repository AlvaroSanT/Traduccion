package com.translateme.alvaro.domain.language

import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.reportUnexpected
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject

class ObserveStudyLanguages
    @Inject
    constructor(
        private val accounts: AccountRepository,
        private val languages: LanguageRepository,
        private val errorReporter: ErrorReporter,
    ) {
        /** Los del usuario de la sesión, sin un orden concreto. Sin sesión, ninguno. */
        @OptIn(ExperimentalCoroutinesApi::class)
        operator fun invoke(): Flow<List<StudyLanguage>> =
            accounts
                .observeSession()
                .flatMapLatest { if (it == null) flowOf(emptyList()) else languages.observeStudyLanguages(it.userId) }
                .reportUnexpected(errorReporter)
    }
