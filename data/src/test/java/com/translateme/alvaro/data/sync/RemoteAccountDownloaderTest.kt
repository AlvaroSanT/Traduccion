package com.translateme.alvaro.data.sync

import android.content.Context
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.translateme.alvaro.data.account.AuthUser
import com.translateme.alvaro.data.account.FakeAuthClient
import com.translateme.alvaro.data.local.ReviewLogEntity
import com.translateme.alvaro.data.local.StudyLanguageEntity
import com.translateme.alvaro.data.local.UserEntity
import com.translateme.alvaro.data.local.inMemoryDatabase
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.domain.srs.Rating
import com.translateme.alvaro.domain.sync.FakeUploadScheduler
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Entrar en un dispositivo con una cuenta que ya se usa en otro. En tiempo real, porque Room usa sus propios hilos. */
@RunWith(RobolectricTestRunner::class)
class RemoteAccountDownloaderTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val database = inMemoryDatabase()
    private val remote = FakeRemoteStore()
    private val auth = FakeAuthClient().apply { currentUser.value = AuthUser("ana", isAnonymous = false) }
    private val reporter = FakeErrorReporter()
    private val uploads = FakeUploadScheduler()
    private val merger = testMerger(database)
    private val syncLock = SyncLock()
    private val config = SyncConfig(pageSize = 2, responseTimeout = 200.milliseconds)

    init {
        val factory =
            object : WorkerFactory() {
                override fun createWorker(
                    appContext: Context,
                    workerClassName: String,
                    workerParameters: WorkerParameters,
                ): ListenableWorker = VocabularyDownloadWorker(appContext, workerParameters, auth, downloader, reporter)
            }
        WorkManagerTestInitHelper.initializeTestWorkManager(
            context,
            Configuration
                .Builder()
                .setWorkerFactory(factory)
                .setExecutor(SynchronousExecutor())
                .build(),
        )
    }

    private val workManager = WorkManager.getInstance(context)
    private val downloader: RemoteAccountDownloader =
        RemoteAccountDownloader(
            database,
            remote,
            merger,
            syncLock,
            uploads,
            workManager,
            { "dispositivo" },
            config,
            Dispatchers.Default,
        )

    @After
    fun tearDown() {
        WorkManagerTestInitHelper.closeWorkDatabase()
        database.close()
    }

    @Test
    fun `una cuenta sin idiomas no da ninguno`() =
        test {
            assertEquals(emptyList<String>(), downloader.downloadLanguages("ana"))
        }

    @Test
    fun `los idiomas de la cuenta vienen del ultimo elegido al primero, y quedan sin descargar`() =
        test {
            givenLanguages("de" to 5, "fr" to 9, "it" to 7)

            assertEquals(listOf("fr", "it", "de"), downloader.downloadLanguages("ana"))

            assertEquals(StudyLanguageEntity("ana", "de", 1, 5, isDirty = false, isDownloaded = false), language("de"))
            assertEquals(emptyList<String>(), uploads.scheduled)
        }

    @Test
    fun `M12 sin red, sin cupo o sin respuesta a tiempo no se sabe si hay idiomas`() =
        test {
            remote.beforeReading = { throw RemoteUnavailableException() }
            assertNull(downloader.downloadLanguages("ana"))

            remote.beforeReading = { awaitCancellation() }
            assertNull(downloader.downloadLanguages("ana"))
        }

    @Test
    fun `se bajan por paginas todas las palabras sin borrar del idioma, con sus repasos, y solo las suyas`() =
        test {
            givenLanguages("de" to 5, "fr" to 4)
            listOf("1", "2", "3").forEach { remote.saveWord("movil", remoteWord(it)) }
            remote.saveWord("movil", remoteWord("4").copy(term = "", translation = "", deletedAt = 3))
            remote.saveWord("movil", remoteWord("5", languageCode = "fr"))
            remote.saveWord("movil", remoteWord("6").copy(reviews = listOf(review("r1", "6"))))
            downloader.downloadLanguages("ana")

            assertTrue(downloader.downloadVocabulary("ana", "de"))

            assertEquals(listOf("1", "2", "3", "6"), terms("de"))
            assertEquals(1, database.wordDao().getStored("ana", "6")?.reps)
            assertEquals(listOf(2, 2, 0), remote.pageSizes)
            assertTrue(language("de").isDownloaded)
            assertFalse(language("fr").isDownloaded)
            assertEquals(emptyList<String>(), terms("fr"))
        }

    @Test
    fun `si la descarga se corta el idioma sigue sin descargar, y al repetir se completa`() =
        test {
            givenLanguages("de" to 5)
            listOf("1", "2", "3").forEach { remote.saveWord("movil", remoteWord(it)) }
            downloader.downloadLanguages("ana")
            remote.beforeReading = { if (remote.pageSizes.size == 1) throw RemoteUnavailableException() }

            assertFalse(downloader.downloadVocabulary("ana", "de"))
            assertFalse(language("de").isDownloaded)

            remote.beforeReading = {}
            assertEquals(listOf("de"), downloader.downloadLanguages("ana"))
            assertTrue(downloader.downloadVocabulary("ana", "de"))
            assertEquals(listOf("1", "2", "3"), terms("de"))
            assertTrue(language("de").isDownloaded)
        }

    @Test
    fun `despues solo se escucha lo que cambie, sin volver a leer lo bajado`() =
        test {
            givenLanguages("de" to 5)
            remote.saveWord("movil", remoteWord("1"))
            downloader.downloadLanguages("ana")
            downloader.downloadVocabulary("ana", "de")
            remote.saveWord("movil", remoteWord("2"))

            whileListening { awaitTerms("1", "2") }

            assertEquals(listOf("2"), remote.deliveredWords.getValue("dispositivo"))
        }

    /** Su cursor es posterior a lo que otro dispositivo hizo mientras aquí nunca se llegó a escuchar. */
    @Test
    fun `si ya se usaba un idioma sin haber escuchado nunca, se pide todo`() =
        test {
            database.studyLanguageDao().insert(StudyLanguageEntity("ana", "de", 1, 1, isDirty = true, isDownloaded = true))
            givenLanguages("de" to 5)
            remote.saveWord("movil", remoteWord("1"))

            downloader.downloadLanguages("ana")
            downloader.downloadVocabulary("ana", "de")
            assertEquals(emptyList<Int>(), remote.pageSizes)

            whileListening { awaitTerms("1") }
        }

    @Test
    fun `los idiomas de aqui sin subir cuentan, y lo que falte en la cuenta se sube`() =
        test {
            database.studyLanguageDao().insert(StudyLanguageEntity("ana", "de", 1, 9, isDirty = true, isDownloaded = true))
            assertEquals(listOf("de"), downloader.downloadLanguages("ana"))
            assertEquals(emptyList<String>(), uploads.scheduled)

            givenLanguages("de" to 5, "fr" to 7)
            assertEquals(listOf("de", "fr"), downloader.downloadLanguages("ana"))

            assertEquals(StudyLanguageEntity("ana", "de", 1, 9, isDirty = true, isDownloaded = true), language("de"))
            assertEquals(listOf("ana"), uploads.scheduled)
        }

    @Test
    fun `una palabra borrada en otro dispositivo mientras se bajaba no vuelve`() =
        test {
            givenLanguages("de" to 5)
            remote.saveWord("movil", remoteWord("1"))
            downloader.downloadLanguages("ana")
            val read = CompletableDeferred<Unit>()
            val answer = CompletableDeferred<Unit>()
            remote.afterReading = {
                remote.afterReading = {}
                read.complete(Unit)
                answer.await()
            }

            whileListening {
                val download = launch { downloader.downloadVocabulary("ana", "de") }
                read.await()
                remote.saveWord("movil", remoteWord("1").copy(term = "", translation = "", deletedAt = 3, revision = "borrada"))
                delay(50.milliseconds)
                answer.complete(Unit)
                download.join()
                withTimeout(5.seconds) { while (database.wordDao().getStored("ana", "1")?.deletedAt == null) delay(5.milliseconds) }
            }

            assertEquals(emptyList<String>(), terms("de"))
        }

    @Test
    fun `los demas idiomas se bajan en segundo plano cuando hay red, y si se corta se reintenta`() =
        test {
            givenLanguages("de" to 5, "fr" to 9, "it" to 7)
            remote.saveWord("movil", remoteWord("1", languageCode = "de"))
            remote.saveWord("movil", remoteWord("2", languageCode = "it"))
            downloader.downloadLanguages("ana")
            downloader.downloadVocabulary("ana", "fr")

            downloader.scheduleRemaining("ana")
            assertEquals(WorkInfo.State.ENQUEUED, work().state)
            assertFalse(language("de").isDownloaded)

            remote.beforeReading = { throw RemoteUnavailableException() }
            driver.setAllConstraintsMet(work().id)
            awaitWork { it.state == WorkInfo.State.ENQUEUED && it.runAttemptCount == 1 }

            remote.beforeReading = {}
            downloader.scheduleRemaining("ana")
            driver.setAllConstraintsMet(work().id)
            awaitWork { it.state == WorkInfo.State.SUCCEEDED }
            assertEquals(listOf("1"), terms("de"))
            assertEquals(listOf("2"), terms("it"))
            assertTrue(language("de").isDownloaded && language("it").isDownloaded)
            assertEquals(emptyList<Throwable>(), reporter.reported)
        }

    @Test
    fun `si ha salido de la cuenta no se baja nada`() =
        test {
            givenLanguages("de" to 5)
            downloader.downloadLanguages("ana")
            auth.currentUser.value = null

            downloader.scheduleRemaining("ana")
            driver.setAllConstraintsMet(work().id)
            awaitWork { it.state == WorkInfo.State.SUCCEEDED }

            assertFalse(language("de").isDownloaded)
        }

    private val driver get() = checkNotNull(WorkManagerTestInitHelper.getTestDriver(context))

    private fun test(block: suspend CoroutineScope.() -> Unit) =
        runBlocking {
            database.userDao().insert(UserEntity("ana", isGuest = false))
            withTimeout(30.seconds) { block() }
        }

    private fun givenLanguages(vararg updatedAt: Pair<String, Long>) =
        updatedAt.forEach { (code, millis) -> remote.saveLanguage("movil", RemoteLanguage(code, addedAt = 1, updatedAt = millis)) }

    private suspend fun language(code: String) = checkNotNull(database.studyLanguageDao().get("ana", code))

    /** Las palabras se llaman como su identificador. */
    private suspend fun terms(languageCode: String) =
        database
            .wordDao()
            .observeAll("ana", languageCode)
            .first()
            .map { it.term }
            .sorted()

    private suspend fun awaitTerms(vararg terms: String) =
        withTimeout(5.seconds) {
            database.wordDao().observeAll("ana", "de").first { words -> words.map { it.term }.sorted() == terms.toList() }
        }

    private suspend fun CoroutineScope.whileListening(block: suspend () -> Unit) {
        val receiver = Downloader(database, remote, merger, syncLock, uploads, { "otro" }, reporter, config, Dispatchers.Default)
        val listening = launch { receiver.receive("ana") }
        block()
        listening.cancelAndJoin()
    }

    private suspend fun work(): WorkInfo = workManager.getWorkInfosForUniqueWorkFlow(vocabularyDownloadWorkName("ana")).first().single()

    private suspend fun awaitWork(condition: (WorkInfo) -> Boolean) {
        withTimeout(10.seconds) {
            workManager.getWorkInfosForUniqueWorkFlow(vocabularyDownloadWorkName("ana")).first { works -> works.any(condition) }
        }
    }

    private fun remoteWord(
        id: String,
        languageCode: String = "de",
    ) = RemoteWord(id, languageCode, id, "traducción", null, 1, 1, null, revision = "remota-$id", reviews = emptyList())

    private fun review(
        id: String,
        wordId: String,
    ) = ReviewLogEntity(id, wordId, Rating.GOOD, reviewedAt = 5, GameMode.SURVIVAL, isSynced = true)
}
