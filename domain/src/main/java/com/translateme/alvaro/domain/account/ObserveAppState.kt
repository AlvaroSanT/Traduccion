package com.translateme.alvaro.domain.account

import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.catchUnexpected
import com.translateme.alvaro.domain.common.reportUnexpected
import com.translateme.alvaro.domain.language.LanguageRepository
import com.translateme.alvaro.domain.sync.UploadScheduler
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import java.time.Clock
import javax.inject.Inject

class ObserveAppState
    @Inject
    constructor(
        private val accounts: AccountRepository,
        private val languages: LanguageRepository,
        private val vocabulary: VocabularyRepository,
        private val uploads: UploadScheduler,
        private val clock: Clock,
        private val errorReporter: ErrorReporter,
    ) {
        /** De quién se han completado ya los borrados: al volver de segundo plano se observa otra vez. */
        private val completedFor = mutableSetOf<String>()

        /**
         * Antes del primer estado de cada usuario hace definitivos los borrados que quedaron pendientes al
         * morir el proceso. Después ya no: el aviso para deshacerlos puede estar a la vista.
         */
        @OptIn(ExperimentalCoroutinesApi::class)
        operator fun invoke(): Flow<AppState> =
            accounts
                .observeSession()
                .flatMapLatest { session -> if (session == null) flowOf(AppState.SignedOut) else observeSignedIn(session) }
                .distinctUntilChanged()
                .reportUnexpected(errorReporter)

        // Provisional: hasta que se prepare la cuenta (US-22), una de Google también pasa a elegir idioma.
        private fun observeSignedIn(session: Session): Flow<AppState> =
            languages
                .observeActiveLanguage(session.userId)
                .map { if (it == null) AppState.NeedsLanguage else AppState.Ready }
                .onStart {
                    completePendingDeletions(session.userId)
                    retryUpload(session.userId)
                }

        /** Si falla se informa y la app se abre igual: las palabras siguen ocultas y se intentará en el próximo arranque. */
        private suspend fun completePendingDeletions(userId: String) {
            if (!completedFor.add(userId)) return
            errorReporter.catchUnexpected(onUnexpected = {}) { vocabulary.confirmDeletions(userId, clock.instant()) }
        }

        /** Tras varios intentos fallidos, el siguiente puede tardar horas: al volver a la app no se espera. */
        private suspend fun retryUpload(userId: String) = errorReporter.catchUnexpected(onUnexpected = {}) { uploads.schedule(userId) }
    }
