package com.translateme.alvaro.domain.sync

import com.translateme.alvaro.domain.account.AccountRepository
import com.translateme.alvaro.domain.account.Session
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.catchUnexpected
import com.translateme.alvaro.domain.language.LanguageRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** Recibe los cambios de otros dispositivos mientras haya una cuenta de Google con idioma activo. De un invitado, nada. */
class ReceiveRemoteChanges
    @Inject
    constructor(
        private val accounts: AccountRepository,
        private val languages: LanguageRepository,
        private val receiver: ChangesReceiver,
        private val errorReporter: ErrorReporter,
    ) {
        /** No vuelve hasta que se cancela, salvo que falle: hay que llamarlo solo mientras la app está en primer plano. */
        @OptIn(ExperimentalCoroutinesApi::class)
        suspend operator fun invoke() =
            errorReporter.catchUnexpected(onUnexpected = {}) {
                accounts
                    .observeSession()
                    .flatMapLatest { session -> if (session == null || session.isGuest) flowOf(null) else observeReady(session) }
                    .distinctUntilChanged()
                    .collectLatest { userId -> if (userId != null) receiver.receive(userId) }
            }

        /** El usuario, o `null` mientras no tenga idioma activo. */
        private fun observeReady(session: Session): Flow<String?> =
            languages.observeActiveLanguage(session.userId).map { language -> session.userId.takeIf { language != null } }
    }
