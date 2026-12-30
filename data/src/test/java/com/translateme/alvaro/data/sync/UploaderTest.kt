package com.translateme.alvaro.data.sync

import com.translateme.alvaro.data.account.AuthUser
import com.translateme.alvaro.data.account.FakeAuthClient
import com.translateme.alvaro.data.local.StudyLanguageEntity
import com.translateme.alvaro.data.local.UserEntity
import com.translateme.alvaro.data.local.inMemoryDatabase
import com.translateme.alvaro.data.vocabulary.RoomVocabularyRepository
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.domain.srs.Rating
import com.translateme.alvaro.domain.srs.ReviewLog
import com.translateme.alvaro.domain.sync.FakeUploadScheduler
import com.translateme.alvaro.domain.vocabulary.newWord
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.util.Locale

/**
 * Los M5 usan Room mientras Firestore contesta. Van en tiempo real: el reloj virtual no espera a los hilos de
 * Room y daría por agotado el tiempo de respuesta.
 */
@RunWith(RobolectricTestRunner::class)
class UploaderTest {
    private val database = inMemoryDatabase()
    private val auth = FakeAuthClient().apply { currentUser.value = AuthUser("ana", isAnonymous = false) }
    private val remote = FakeRemoteStore()
    private val reporter = FakeErrorReporter()
    private var lastId = 0
    private var lastDeviceId = 0
    private val vocabulary =
        RoomVocabularyRepository(database, database.wordDao(), database.reviewLogDao(), FakeUploadScheduler()) { "revision-${++lastId}" }
    private val uploader = uploader(SyncConfig())

    @After
    fun tearDown() = database.close()

    @Test
    fun `sube los idiomas y las palabras, y no queda nada pendiente`() =
        runTest {
            givenAccount()
            addWord("1")
            vocabulary.addReviews("ana", listOf(review("r1", "1"))) { word, _ -> word.srs }

            assertEquals(UploadResult.DONE, uploader.upload("ana"))

            assertEquals(listOf("de"), remote.languages.map { it.languageCode })
            val upload = remote.wordRequests.single().single()
            assertEquals(listOf("r1"), upload.reviews.map { it.id })
            val word = checkNotNull(database.wordDao().get("ana", "1"))
            assertEquals(upload.revision, word.remoteRevision)
            assertNull(word.pendingRevision)
            assertFalse(word.isContentDirty)
            assertTrue(
                database
                    .reviewLogDao()
                    .getForWord("ana", "1")
                    .single()
                    .isSynced,
            )

            uploader.upload("ana")
            assertEquals(1, remote.languages.size)
            assertEquals(1, remote.wordRequests.size)
            assertEquals(0, remote.reads)
        }

    @Test
    fun `los repasos ya subidos no se vuelven a enviar`() =
        runTest {
            givenAccount()
            addWord("1")
            vocabulary.addReviews("ana", listOf(review("r1", "1"))) { word, _ -> word.srs }
            uploader.upload("ana")

            vocabulary.addReviews("ana", listOf(review("r2", "1"))) { word, _ -> word.srs }
            uploader.upload("ana")

            val upload = remote.wordRequests.last().single()
            assertEquals(listOf("r2"), upload.reviews.map { it.id })
            assertFalse(upload.word.isContentDirty)
        }

    @Test
    fun `M5 si se edita mientras se sube, la segunda version tambien se sube`() =
        runBlocking {
            givenAccount()
            addWord("1")
            remote.afterSaving = {
                remote.afterSaving = {}
                vocabulary.updateWord("ana", word("1", term = "Haus"))
            }
            // El primero que se envía es el idioma.
            database.studyLanguageDao().confirmUpload("ana", "de", 1)

            uploader.upload("ana")

            val word = checkNotNull(database.wordDao().get("ana", "1"))
            assertTrue(word.isContentDirty)
            assertEquals("revision-1", word.remoteRevision)
            assertEquals("revision-2", word.pendingRevision)

            uploader.upload("ana")

            assertEquals(listOf("Umweg", "Haus"), remote.wordRequests.map { it.single().word.term })
            assertNull(database.wordDao().get("ana", "1")?.pendingRevision)
            assertEquals(emptyList<Throwable>(), reporter.reported)
        }

    @Test
    fun `M5 si el trabajo se sustituye a mitad de una subida, el nuevo espera y su version se acepta`() =
        runBlocking {
            givenAccount()
            addWord("1")
            database.studyLanguageDao().confirmUpload("ana", "de", 1)
            val saved = CompletableDeferred<Unit>()
            val answer = CompletableDeferred<Unit>()
            remote.afterSaving = {
                saved.complete(Unit)
                answer.await()
            }

            val first = launch { uploader.upload("ana") }
            saved.await()
            vocabulary.updateWord("ana", word("1", term = "Haus"))
            first.cancel()
            val second = launch { uploader.upload("ana") }
            answer.complete(Unit)
            second.join()

            assertEquals(listOf("Umweg", "Haus"), remote.wordRequests.map { it.single().word.term })
            assertEquals("revision-2", database.wordDao().get("ana", "1")?.remoteRevision)
            assertNull(database.wordDao().get("ana", "1")?.pendingRevision)
            assertEquals(emptyList<Throwable>(), reporter.reported)
        }

    @Test
    fun `M5 un idioma que se vuelve a elegir mientras se sube sigue pendiente`() =
        runBlocking {
            givenAccount()
            remote.afterSaving = { database.studyLanguageDao().markSelected("ana", "de", 9) }

            uploader.upload("ana")

            assertEquals(listOf(9L), database.studyLanguageDao().getDirty("ana").map { it.updatedAt })
        }

    @Test
    fun `sin red o sin cupo los cambios esperan, y al volver se suben`() =
        runTest {
            givenAccount()
            addWord("1")
            remote.beforeAnswer = { throw RemoteUnavailableException() }

            assertEquals(UploadResult.RETRY, uploader.upload("ana"))
            assertEquals("revision-1", database.wordDao().get("ana", "1")?.pendingRevision)
            assertEquals(1, database.studyLanguageDao().getDirty("ana").size)

            remote.beforeAnswer = {}
            assertEquals(UploadResult.DONE, uploader.upload("ana"))
            assertNull(database.wordDao().get("ana", "1")?.pendingRevision)
            // Es lo normal: no hay nada de lo que informar.
            assertEquals(emptyList<Throwable>(), reporter.reported)
        }

    @Test
    fun `si Firestore no contesta se reintenta mas tarde`() =
        runTest {
            givenAccount()
            addWord("1")
            remote.beforeAnswer = { awaitCancellation() }

            assertEquals(UploadResult.RETRY, uploader.upload("ana"))
            assertEquals("revision-1", database.wordDao().get("ana", "1")?.pendingRevision)
        }

    @Test
    fun `si se pierde la confirmacion, repetir el envio se acepta`() =
        runTest {
            givenAccount()
            addWord("1")
            database.studyLanguageDao().confirmUpload("ana", "de", 1)
            remote.afterSaving = { throw RemoteUnavailableException() }
            uploader.upload("ana")
            remote.afterSaving = {}

            assertEquals(UploadResult.DONE, uploader.upload("ana"))

            assertEquals("revision-1", database.wordDao().get("ana", "1")?.remoteRevision)
            assertNull(database.wordDao().get("ana", "1")?.pendingRevision)
        }

    @Test
    fun `una palabra rechazada sigue pendiente y se informa, sin impedir que se suban las demas`() =
        runTest {
            givenAccount()
            listOf("1", "2", "3").forEach { addWord(it) }
            remote.revisions["2"] = "de-otro-dispositivo"

            assertEquals(UploadResult.DONE, uploader.upload("ana"))

            assertEquals(
                listOf(null, "revision-2", null),
                listOf("1", "2", "3").map { database.wordDao().get("ana", it)?.pendingRevision },
            )
            assertTrue(reporter.reported.single() is RequestRejectedException)
        }

    @Test
    fun `un fallo inesperado se informa y se reintenta`() =
        runTest {
            givenAccount()
            remote.beforeAnswer = { throw IllegalStateException() }

            assertEquals(UploadResult.RETRY, uploader.upload("ana"))
            assertEquals(1, reporter.reported.size)
        }

    @Test
    fun `sube por lotes`() =
        runTest {
            givenAccount()
            listOf("1", "2", "3").forEach { addWord(it) }

            uploader(SyncConfig(batchSize = 2)).upload("ana")

            assertEquals(listOf(2, 1), remote.wordRequests.map { it.size })
            assertEquals(emptyList<String>(), database.wordDao().getPendingUploadIds("ana"))
        }

    @Test
    fun `un borrado que aun se puede deshacer no se sube, y el definitivo si`() =
        runTest {
            givenAccount()
            addWord("1")
            vocabulary.markForDeletion("ana", "1", Instant.ofEpochMilli(5))
            uploader.upload("ana")
            assertEquals(0, remote.wordRequests.size)

            vocabulary.confirmDeletions("ana", Instant.ofEpochMilli(6))
            uploader.upload("ana")

            assertEquals(
                6L,
                remote.wordRequests
                    .single()
                    .single()
                    .word.deletedAt,
            )
            assertEquals(emptyList<String>(), database.wordDao().getPendingUploadIds("ana"))
        }

    @Test
    fun `el identificador del dispositivo se crea una vez`() =
        runTest {
            givenAccount()
            uploader.upload("ana")
            val deviceId = database.syncStateDao().get("ana")?.deviceId

            uploader.upload("ana")

            assertEquals("dispositivo-1", deviceId)
            assertEquals(deviceId, database.syncStateDao().get("ana")?.deviceId)
        }

    @Test
    fun `M13 de un invitado que anade y juega no se sube nada`() =
        runTest {
            auth.currentUser.value = AuthUser("ana", isAnonymous = true)
            givenAccount(isGuest = true)
            addWord("1")
            vocabulary.addReviews("ana", listOf(review("r1", "1"))) { word, _ -> word.srs }

            assertEquals(UploadResult.DONE, uploader.upload("ana"))

            assertNothingSent()
        }

    @Test
    fun `sin sesion, o con la de otro usuario, no se sube nada`() =
        runTest {
            givenAccount()
            addWord("1")

            listOf(null, AuthUser("luis", isAnonymous = false)).forEach {
                auth.currentUser.value = it
                assertEquals(UploadResult.DONE, uploader.upload("ana"))
            }

            assertNothingSent()
            assertEquals("revision-1", database.wordDao().get("ana", "1")?.pendingRevision)
        }

    private fun assertNothingSent() {
        assertEquals(0, remote.languages.size)
        assertEquals(0, remote.wordRequests.size)
    }

    private fun uploader(config: SyncConfig) =
        Uploader(database, auth, remote, testMerger(database), {
            "dispositivo-${++lastDeviceId}"
        }, reporter, config, SyncLock())

    private suspend fun givenAccount(isGuest: Boolean = false) {
        database.userDao().insert(UserEntity("ana", isGuest))
        database.studyLanguageDao().insert(
            StudyLanguageEntity("ana", "de", addedAt = 1, updatedAt = 1, isDirty = true, isDownloaded = true),
        )
    }

    private suspend fun addWord(id: String) = vocabulary.addWord("ana", word(id))

    private fun word(
        id: String,
        term: String = "Umweg",
    ) = newWord(id, "de", term, "rodeo", null, Locale.forLanguageTag("es"), Instant.EPOCH)

    private fun review(
        id: String,
        wordId: String,
    ) = ReviewLog(id, wordId, Rating.GOOD, Instant.ofEpochMilli(3), GameMode.SURVIVAL)
}
