package com.translateme.alvaro.data.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/** No muestra ninguna notificación: sincronizar no se ve. */
@HiltWorker
internal class UploadWorker
    @AssistedInject
    constructor(
        @Assisted context: Context,
        @Assisted parameters: WorkerParameters,
        private val uploader: Uploader,
    ) : CoroutineWorker(context, parameters) {
        override suspend fun doWork(): Result =
            when (uploader.upload(checkNotNull(inputData.getString(USER_ID)))) {
                UploadResult.DONE -> Result.success()
                UploadResult.RETRY -> Result.retry()
            }

        companion object {
            const val USER_ID = "userId"
        }
    }
