package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.WriteResult
import com.translateme.alvaro.domain.common.catchUnexpected
import kotlinx.coroutines.flow.first
import javax.inject.Inject

class UndoDeletions
    @Inject
    constructor(
        private val accounts: AccountRepository,
        private val vocabulary: VocabularyRepository,
        private val errorReporter: ErrorReporter,
    ) {
        /** Recupera, con su historial, todas las palabras con el borrado pendiente. */
        suspend operator fun invoke(): WriteResult =
            errorReporter.catchUnexpected(onUnexpected = { WriteResult.Unexpected }) {
                val userId = checkNotNull(accounts.observeSession().first()) { "No hay sesión" }.userId
                vocabulary.undoDeletions(userId)
                WriteResult.Done
            }
    }
