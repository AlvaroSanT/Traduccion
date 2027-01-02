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
        private val emptyAccount: EmptyAccount,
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
                .flatMapLatest { session -> if (session == null) observeSignedOut() else observeSignedIn(session) }
                .distinctUntilChanged()
                .reportUnexpected(errorReporter)

        /** Al volver a entrar, la cuenta se consulta otra vez. */
        private fun observeSignedOut(): Flow<AppState> = flowOf(AppState.SignedOut).onStart { emptyAccount.set(null) }

        @OptIn(ExperimentalCoroutinesApi::class)
        private fun observeSignedIn(session: Session): Flow<AppState> =
            languages
                .observeActiveLanguage(session.userId)
                .flatMapLatest { language ->
                    when {
                        language != null -> flowOf(AppState.Ready)
                        session.isGuest -> flowOf(AppState.NeedsLanguage)
                        else -> observeWithoutLanguage(session.userId)
                    }
                }.onStart {
                    completePendingDeletions(session.userId)
                    retryUpload(session.userId)
                }

        /** Solo elige idioma si el servidor ha confirmado que la cuenta no tiene ninguno. */
        private fun observeWithoutLanguage(userId: String): Flow<AppState> =
            emptyAccount.userId.map { if (it == userId) AppState.NeedsLanguage else AppState.PreparingAccount }

        /** Si falla se informa y la app se abre igual: las palabras siguen ocultas y se intentará en el próximo arranque. */
        private suspend fun completePendingDeletions(userId: String) {
            if (!completedFor.add(userId)) return
            errorReporter.catchUnexpected(onUnexpected = {}) { vocabulary.confirmDeletions(userId, clock.instant()) }
        }

        /** Tras varios intentos fallidos, el siguiente puede tardar horas: al volver a la app no se espera. */
        private suspend fun retryUpload(userId: String) = errorReporter.catchUnexpected(onUnexpected = {}) { uploads.schedule(userId) }
    }
