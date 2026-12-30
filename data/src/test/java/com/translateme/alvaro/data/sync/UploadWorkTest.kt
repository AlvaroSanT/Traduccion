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
import com.translateme.alvaro.data.local.StudyLanguageEntity
import com.translateme.alvaro.data.local.UserEntity
import com.translateme.alvaro.data.local.inMemoryDatabase
import com.translateme.alvaro.data.vocabulary.RoomVocabularyRepository
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.vocabulary.newWord
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.time.Instant
import java.util.Locale
import kotlin.time.Duration.Companion.seconds

/** De guardar en Room a que llegue a Firestore, con WorkManager de verdad. */
@RunWith(RobolectricTestRunner::class)
class UploadWorkTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val database = inMemoryDatabase()
    private val remote = FakeRemoteStore()
    private val auth = FakeAuthClient().apply { currentUser.value = AuthUser("ana", isAnonymous = false) }
    private var lastId = 0

    init {
        val uploader =
            Uploader(database, auth, remote, testMerger(database), { "dispositivo" }, FakeErrorReporter(), SyncConfig(), SyncLock())
        val factory =
            object : WorkerFactory() {
                override fun createWorker(
                    appContext: Context,
                    workerClassName: String,
                    workerParameters: WorkerParameters,
                ): ListenableWorker = UploadWorker(appContext, workerParameters, uploader)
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
    private val vocabulary =
        RoomVocabularyRepository(
            database,
            database.wordDao(),
            database.reviewLogDao(),
            WorkManagerUploadScheduler(workManager, database.userDao(), SyncConfig()),
        ) { "revision-${++lastId}" }

    @After
    fun tearDown() {
        WorkManagerTestInitHelper.closeWorkDatabase()
        database.close()
    }

    @Test
    fun `lo que se guarda sin conexion espera, y se sube cuando vuelve`() =
        runBlocking {
            givenAccount(isGuest = false)
            addWord("1")

            val work = works().single()
            driver.setInitialDelayMet(work.id)
            assertEquals(WorkInfo.State.ENQUEUED, works().single().state)
            assertEquals(0, remote.wordRequests.size)

            driver.setAllConstraintsMet(work.id)
            awaitWork { it.state == WorkInfo.State.SUCCEEDED }

            assertEquals(listOf("1"), remote.wordRequests.single().map { it.word.id })
            assertNull(database.wordDao().get("ana", "1")?.pendingRevision)
        }

    @Test
    fun `varios cambios seguidos se suben juntos`() =
        runBlocking {
            givenAccount(isGuest = false)
            addWord("1")
            val first = works().single()
            addWord("2")

            val work = works().single()
            assertNotEquals(first.id, work.id)
            driver.setInitialDelayMet(work.id)
            driver.setAllConstraintsMet(work.id)
            awaitWork { it.state == WorkInfo.State.SUCCEEDED }

            assertEquals(
                setOf("1", "2"),
                remote.wordRequests
                    .single()
                    .map { it.word.id }
                    .toSet(),
            )
        }

    @Test
    fun `sin cupo el trabajo queda esperando para reintentarlo`() =
        runBlocking {
            givenAccount(isGuest = false)
            remote.beforeAnswer = { throw RemoteUnavailableException() }
            addWord("1")

            val work = works().single()
            driver.setInitialDelayMet(work.id)
            driver.setAllConstraintsMet(work.id)

            awaitWork { it.state == WorkInfo.State.ENQUEUED && it.runAttemptCount == 1 }
            assertEquals("revision-1", database.wordDao().get("ana", "1")?.pendingRevision)
        }

    @Test
    fun `M13 los cambios de un invitado no encolan ningun trabajo`() =
        runBlocking {
            givenAccount(isGuest = true)

            addWord("1")

            assertEquals(emptyList<WorkInfo>(), works())
        }

    private val driver get() = checkNotNull(WorkManagerTestInitHelper.getTestDriver(context))

    private suspend fun works(): List<WorkInfo> = workManager.getWorkInfosForUniqueWorkFlow(uploadWorkName("ana")).first()

    private suspend fun awaitWork(condition: (WorkInfo) -> Boolean) {
        withTimeout(10.seconds) {
            workManager.getWorkInfosForUniqueWorkFlow(uploadWorkName("ana")).first { works -> works.any(condition) }
        }
    }

    private suspend fun givenAccount(isGuest: Boolean) {
        database.userDao().insert(UserEntity("ana", isGuest))
        database.studyLanguageDao().insert(
            StudyLanguageEntity("ana", "de", addedAt = 1, updatedAt = 1, isDirty = false, isDownloaded = true),
        )
    }

    private suspend fun addWord(id: String) =
        vocabulary.addWord("ana", newWord(id, "de", "Umweg", "rodeo", null, Locale.forLanguageTag("es"), Instant.EPOCH))
}
