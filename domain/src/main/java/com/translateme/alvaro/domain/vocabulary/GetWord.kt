package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.catchUnexpected
import kotlinx.coroutines.flow.first
import javax.inject.Inject

class GetWord
    @Inject
    constructor(
        private val accounts: AccountRepository,
        private val vocabulary: VocabularyRepository,
        private val errorReporter: ErrorReporter,
    ) {
        /** `null` si no existe, si está borrada o si no se ha podido leer. */
        suspend operator fun invoke(id: String): Word? =
            errorReporter.catchUnexpected(onUnexpected = { null }) {
                val userId = checkNotNull(accounts.observeSession().first()) { "No hay sesión" }.userId
                vocabulary.getWord(userId, id)
            }
    }
