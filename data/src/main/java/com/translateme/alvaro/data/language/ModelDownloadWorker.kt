package com.translateme.alvaro.data.language

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.google.mlkit.common.MlKitException
import com.translateme.alvaro.domain.common.ErrorReporter
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlin.coroutines.cancellation.CancellationException

private const val FROM = "from"
private const val TO = "to"

/** Lo que recibe [ModelDownloadWorker]. */
internal fun modelPair(
    from: String,
    to: String,
): Data = workDataOf(FROM to from, TO to to)

/** Descarga los modelos que falten de un par. Si no puede, lo reintenta WorkManager. */
@HiltWorker
internal class ModelDownloadWorker
    @AssistedInject
    constructor(
        @Assisted context: Context,
        @Assisted parameters: WorkerParameters,
        private val client: ModelClient,
        private val errorReporter: ErrorReporter,
    ) : CoroutineWorker(context, parameters) {
        override suspend fun doWork(): Result =
            try {
                val from = checkNotNull(inputData.getString(FROM))
                val to = checkNotNull(inputData.getString(TO))
                client.missing(from, to).forEach { client.download(it) }
                Result.success()
            } catch (cancellation: CancellationException) {
                throw cancellation
            } catch (error: Exception) {
                // Los de ML Kit son conocidos: sin red o sin sitio.
                if (error !is MlKitException) errorReporter.report(error)
                Result.retry()
            }
    }
