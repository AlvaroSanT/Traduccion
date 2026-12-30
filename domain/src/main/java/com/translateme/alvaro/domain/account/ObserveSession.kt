package com.translateme.alvaro.domain.account

import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.reportUnexpected
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class ObserveSession
    @Inject
    constructor(
        private val accounts: AccountRepository,
        private val errorReporter: ErrorReporter,
    ) {
        /** `null` si no hay sesión. */
        operator fun invoke(): Flow<Session?> = accounts.observeSession().reportUnexpected(errorReporter)
    }
