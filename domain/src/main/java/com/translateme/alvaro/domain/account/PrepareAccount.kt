package com.translateme.alvaro.domain.account

import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.catchUnexpected
import com.translateme.alvaro.domain.language.LanguageRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject

class PrepareAccount
    @Inject
    constructor(
        private val accounts: AccountRepository,
        private val languages: LanguageRepository,
        private val downloader: AccountDownloader,
        private val emptyAccount: EmptyAccount,
        private val errorReporter: ErrorReporter,
    ) {
        /**
         * Deja activo el último idioma que se eligió en la cuenta de la sesión, con su vocabulario descargado.
         * [onDownloadStarted] avisa de que la cuenta tiene idiomas y empieza la descarga.
         */
        suspend operator fun invoke(onDownloadStarted: () -> Unit): PrepareAccountResult =
            errorReporter.catchUnexpected(onUnexpected = { PrepareAccountResult.Failed }) {
                val session = checkNotNull(accounts.observeSession().first()) { "No hay sesión" }
                check(!session.isGuest) { "Un invitado no tiene nada que bajar" }
                prepare(session.userId, onDownloadStarted)
            }

        private suspend fun prepare(
            userId: String,
            onDownloadStarted: () -> Unit,
        ): PrepareAccountResult {
            return PrepareAccountResult.Failed
        }
    }
