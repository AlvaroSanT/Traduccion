package com.translateme.alvaro.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.translateme.alvaro.data.account.AuthClient
import com.translateme.alvaro.domain.common.ErrorReporter
import com.translateme.alvaro.domain.common.catchUnexpected
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

/** Baja el vocabulario de los idiomas que no son el activo. No muestra ninguna notificación: sincronizar no se ve. */
@HiltWorker
internal class VocabularyDownloadWorker
    @AssistedInject
    constructor(
        @Assisted context: Context,
        @Assisted parameters: WorkerParameters,
        private val authClient: AuthClient,
        private val downloader: RemoteAccountDownloader,
        private val errorReporter: ErrorReporter,
    ) : CoroutineWorker(context, parameters) {
        override suspend fun doWork(): Result =
            errorReporter.catchUnexpected(onUnexpected = { Result.retry() }) {
                val userId = checkNotNull(inputData.getString(USER_ID))
                try {
                    // Si ha salido de la cuenta, se bajarán cuando vuelva a entrar.
                    if (authClient.observeUser().first()?.id == userId) downloader.downloadRemaining(userId)
                    Result.success()
                } catch (_: RemoteUnavailableException) {
                    Result.retry()
                }
            }

        companion object {
            const val USER_ID = "userId"
        }
    }
