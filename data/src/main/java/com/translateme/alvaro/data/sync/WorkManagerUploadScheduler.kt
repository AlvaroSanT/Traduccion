package com.translateme.alvaro.data.sync

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.translateme.alvaro.data.local.UserDao
import com.translateme.alvaro.domain.sync.UploadScheduler
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/** Un trabajo por usuario, que sobrevive a cerrar la app y espera a tener red. */
internal class WorkManagerUploadScheduler
    @Inject
    constructor(
        private val workManager: WorkManager,
        private val userDao: UserDao,
        private val config: SyncConfig,
    ) : UploadScheduler {
        override suspend fun schedule(userId: String) {
            if (userDao.isGuest(userId) != false) return
            val request =
                OneTimeWorkRequestBuilder<UploadWorker>()
                    .setInputData(workDataOf(UploadWorker.USER_ID to userId))
                    .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
                    .setInitialDelay(config.uploadDelay.inWholeMilliseconds, TimeUnit.MILLISECONDS)
                    .setBackoffCriteria(
                        BackoffPolicy.EXPONENTIAL,
                        config.firstRetryDelay.inWholeMilliseconds,
                        TimeUnit.MILLISECONDS,
                    ).build()
            workManager.enqueueUniqueWork(uploadWorkName(userId), ExistingWorkPolicy.REPLACE, request)
        }
    }

internal fun uploadWorkName(userId: String) = "upload-$userId"
