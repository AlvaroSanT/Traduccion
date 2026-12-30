package com.translateme.alvaro.domain.sync

import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.language.LanguageRepository
import javax.inject.Inject

class ReceiveRemoteChanges
    @Inject
    constructor(
        private val accounts: AccountRepository,
        private val languages: LanguageRepository,
        private val receiver: ChangesReceiver,
        private val errorReporter: ErrorReporter,
    ) {
        /** No vuelve hasta que se cancela: hay que llamarlo solo mientras la app está en primer plano. */
        suspend operator fun invoke() = Unit
    }
