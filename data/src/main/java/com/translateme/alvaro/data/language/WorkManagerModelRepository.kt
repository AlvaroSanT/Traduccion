package com.translateme.alvaro.data.language

import android.os.Build
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.await
import com.translateme.alvaro.domain.language.ModelRepository
import com.translateme.alvaro.domain.language.ModelStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** Un trabajo único por par de idiomas. Si los modelos están o no lo dice siempre ML Kit. */
internal class WorkManagerModelRepository
    @Inject
    constructor(
        private val workManager: WorkManager,
        private val client: ModelClient,
    ) : ModelRepository {
        override fun observeStatus(
            from: String,
            to: String,
        ): Flow<ModelStatus?> =
            workManager
                .getWorkInfosForUniqueWorkFlow(workName(from, to))
                .map { works -> if (client.missing(from, to).isEmpty()) ModelStatus.READY else works.firstOrNull()?.toStatus() }
                .distinctUntilChanged()

        override suspend fun downloadMissing(
            from: String,
            to: String,
        ): Int {
            val missing = client.missing(from, to).size
            if (missing > 0) enqueue(from, to, ExistingWorkPolicy.KEEP)
            return missing
        }

        override suspend fun retryDownload(
            from: String,
            to: String,
        ) = enqueue(from, to, ExistingWorkPolicy.REPLACE)

        private suspend fun enqueue(
            from: String,
            to: String,
            policy: ExistingWorkPolicy,
        ) {
            // Entre reintentos, la espera de WorkManager ya es exponencial.
            val request =
                OneTimeWorkRequestBuilder<ModelDownloadWorker>()
                    .setConstraints(Constraints(requiredNetworkType = NetworkType.CONNECTED))
                    .setInputData(modelPair(from, to))
                    .build()
            workManager.enqueueUniqueWork(workName(from, to), policy, request).await()
        }

        private fun workName(
            from: String,
            to: String,
        ) = "model-$from-$to"
    }

/**
 * Si espera para reintentar tras un fallo. El número de intentos no basta: también sube cuando el sistema lo para, por
 * ejemplo al quedarse sin red. Antes de Android 12 no se puede distinguir, y eso cuenta como un fallo.
 */
private val WorkInfo.hasFailed: Boolean
    get() = runAttemptCount > 0 && (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || stopReason == WorkInfo.STOP_REASON_NOT_STOPPED)

/** `null` si ya ha terminado. */
private fun WorkInfo.toStatus(): ModelStatus? =
    when (state) {
        WorkInfo.State.RUNNING -> ModelStatus.DOWNLOADING
        WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> if (hasFailed) ModelStatus.FAILED else ModelStatus.WAITING_FOR_CONNECTION
        WorkInfo.State.FAILED -> ModelStatus.FAILED
        WorkInfo.State.SUCCEEDED, WorkInfo.State.CANCELLED -> null
    }
