package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.WriteResult
import com.translateme.alvaro.domain.common.catchUnexpected
import kotlinx.coroutines.flow.first
import java.time.Clock
import javax.inject.Inject

class ConfirmDeletions
    @Inject
    constructor(
        private val accounts: AccountRepository,
        private val vocabulary: VocabularyRepository,
        private val clock: Clock,
        private val errorReporter: ErrorReporter,
    ) {
        /** Hace definitivos todos los borrados pendientes. */
        suspend operator fun invoke(): WriteResult =
            errorReporter.catchUnexpected(onUnexpected = { WriteResult.Unexpected }) {
                val userId = checkNotNull(accounts.observeSession().first()) { "No hay sesión" }.userId
                vocabulary.confirmDeletions(userId, clock.instant())
                WriteResult.Done
            }
    }
