package com.translateme.alvaro.data.language

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.Data
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.google.common.util.concurrent.Futures
import com.google.mlkit.common.MlKitException
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.language.ModelStatus
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Duration.Companion.seconds

/** El repositorio y su trabajo, con WorkManager de verdad. La red llega cuando lo dice cada test. */
@RunWith(RobolectricTestRunner::class)
class ModelDownloadTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val client = FakeModelClient()
    private val reporter = FakeErrorReporter()
    private val workerFactory =
        object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters,
            ): ListenableWorker = ModelDownloadWorker(appContext, workerParameters, client, reporter)
        }
    private lateinit var workManager: WorkManager
    private lateinit var repository: WorkManagerModelRepository

    @Before
    fun setUp() {
        val configuration =
            Configuration
                .Builder()
                .setExecutor(SynchronousExecutor())
                .setWorkerFactory(workerFactory)
                .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, configuration)
        workManager = WorkManager.getInstance(context)
        repository = WorkManagerModelRepository(workManager, client)
    }

    @Test
    fun `C4 el primer idioma descarga los dos modelos, con cualquier red`() =
        runBlocking {
            assertEquals(2, repository.downloadMissing("de", "es"))
            assertEquals(NetworkType.CONNECTED, work("de", "es").constraints.requiredNetworkType)

            connect("de", "es")

            awaitStatus("de", "es", ModelStatus.READY)
            assertEquals(listOf("de", "es"), client.requested)
        }

    @Test
    fun `C5 el segundo descarga solo el suyo`() =
        runBlocking {
            client.downloaded += "es"

            assertEquals(1, repository.downloadMissing("fr", "es"))
            connect("fr", "es")

            awaitStatus("fr", "es", ModelStatus.READY)
            assertEquals(listOf("fr"), client.requested)
        }

    @Test
    fun `si no falta ninguno no se pide nada y el par esta listo`() =
        runBlocking {
            client.downloaded += listOf("de", "es")

            assertEquals(0, repository.downloadMissing("de", "es"))

            assertEquals(emptyList<WorkInfo>(), works("de", "es"))
            awaitStatus("de", "es", ModelStatus.READY)
        }

    @Test
    fun `si falta alguno y nadie lo ha pedido no hay estado`() =
        runBlocking { assertEquals(null, repository.observeStatus("de", "es").first()) }

    @Test
    fun `sin conexion espera, y al volver se descarga sola`() =
        runBlocking {
            repository.downloadMissing("de", "es")
            awaitStatus("de", "es", ModelStatus.WAITING_FOR_CONNECTION)
            assertEquals(emptyList<String>(), client.requested)

            val download = CompletableDeferred<Unit>()
            client.onDownload = { download.await() }
            connect("de", "es")
            awaitStatus("de", "es", ModelStatus.DOWNLOADING)

            download.complete(Unit)
            awaitStatus("de", "es", ModelStatus.READY)
        }

    @Test
    fun `si falla queda pendiente de reintentar, y Reintentar la vuelve a pedir desde cero`() =
        runBlocking {
            client.onDownload = { throw MlKitException("Sin sitio", MlKitException.NOT_ENOUGH_SPACE) }
            repository.downloadMissing("de", "es")
            connect("de", "es")
            awaitStatus("de", "es", ModelStatus.FAILED)
            val failed = work("de", "es")
            assertEquals(WorkInfo.State.ENQUEUED, failed.state)
            // Es un fallo conocido: no se informa.
            assertEquals(emptyList<Throwable>(), reporter.reported)

            client.onDownload = {}
            repository.retryDownload("de", "es")
            awaitStatus("de", "es", ModelStatus.WAITING_FOR_CONNECTION)
            assertNotEquals(failed.id, work("de", "es").id)

            connect("de", "es")
            awaitStatus("de", "es", ModelStatus.READY)
        }

    @Test
    fun `pedir otra vez lo que ya esta pedido no empieza de nuevo`() =
        runBlocking {
            repository.downloadMissing("de", "es")
            val first = work("de", "es").id

            repository.downloadMissing("de", "es")

            assertEquals(first, work("de", "es").id)
        }

    @Test
    fun `un fallo desconocido se informa y tambien se reintenta`() =
        runBlocking {
            client.onDownload = { throw IllegalStateException() }

            assertEquals(ListenableWorker.Result.retry(), worker(mutableListOf()).startWork().get())

            assertEquals(1, reporter.reported.size)
        }

    /** Si no, al pararse por quedarse sin red parecería que ha vuelto a fallar. */
    @Test
    fun `al volver a intentarlo se olvida el fallo anterior`() =
        runBlocking {
            val progress = mutableListOf<Data>()

            assertEquals(ListenableWorker.Result.success(), worker(progress).startWork().get())

            assertEquals(listOf(Data.EMPTY), progress)
        }

    private fun worker(progress: MutableList<Data>) =
        TestListenableWorkerBuilder<ModelDownloadWorker>(context, modelPair("de", "es"))
            .setWorkerFactory(workerFactory)
            .setProgressUpdater { _, _, data ->
                progress += data
                Futures.immediateFuture(null)
            }.build()

    private suspend fun awaitStatus(
        from: String,
        to: String,
        status: ModelStatus,
    ) {
        withTimeout(10.seconds) { repository.observeStatus(from, to).first { it == status } }
    }

    private suspend fun connect(
        from: String,
        to: String,
    ) = checkNotNull(WorkManagerTestInitHelper.getTestDriver(context)).setAllConstraintsMet(work(from, to).id)

    private suspend fun work(
        from: String,
        to: String,
    ) = works(from, to).single()

    private suspend fun works(
        from: String,
        to: String,
    ) = workManager.getWorkInfosForUniqueWorkFlow("model-$from-$to").first()
}

private class FakeModelClient : ModelClient {
    val downloaded = mutableSetOf("en")
    val requested = mutableListOf<String>()
    var onDownload: suspend () -> Unit = {}

    override suspend fun isDownloaded(languageCode: String): Boolean = languageCode in downloaded

    override suspend fun download(languageCode: String) {
        requested += languageCode
        onDownload()
        downloaded += languageCode
    }
}
