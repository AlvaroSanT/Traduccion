package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.reportUnexpected
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject

class ObservePendingDeletionCount
    @Inject
    constructor(
        private val accounts: AccountRepository,
        private val vocabulary: VocabularyRepository,
        private val errorReporter: ErrorReporter,
    ) {
        /** Cuántos borrados se pueden deshacer todavía. */
        @OptIn(ExperimentalCoroutinesApi::class)
        operator fun invoke(): Flow<Int> =
            accounts
                .observeSession()
                .flatMapLatest { session -> if (session == null) flowOf(0) else vocabulary.observePendingDeletionCount(session.userId) }
                .reportUnexpected(errorReporter)
    }
