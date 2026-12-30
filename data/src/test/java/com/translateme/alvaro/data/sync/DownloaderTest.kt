package com.translateme.alvaro.data.sync

import com.translateme.alvaro.data.account.AuthUser
import com.translateme.alvaro.data.account.FakeAuthClient
import com.translateme.alvaro.data.local.ReviewLogEntity
import com.translateme.alvaro.data.local.StudyLanguageEntity
import com.translateme.alvaro.data.local.UserEntity
import com.translateme.alvaro.data.local.WordEntity
import com.translateme.alvaro.data.local.inMemoryDatabase
import com.translateme.alvaro.data.vocabulary.RoomVocabularyRepository
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.domain.srs.FsrsScheduler
import com.translateme.alvaro.domain.srs.Rating
import com.translateme.alvaro.domain.srs.ReviewLog
import com.translateme.alvaro.domain.srs.SrsConfig
import com.translateme.alvaro.domain.srs.replay
import com.translateme.alvaro.domain.sync.FakeUploadScheduler
import com.translateme.alvaro.domain.vocabulary.newWord
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Dos dispositivos con la misma cuenta y un Firestore en común. En tiempo real, porque Room usa sus propios hilos. */
@RunWith(RobolectricTestRunner::class)
class DownloaderTest {
    private val remote = FakeRemoteStore()
    private val phone = Device("movil")
    private val tablet = Device("tablet")

    @After
    fun tearDown() {
        phone.database.close()
        tablet.database.close()
    }

    @Test
    fun `lo que se anade, edita o borra en un dispositivo aparece en el otro mientras tiene la app abierta`() =
        twoDevices {
            val listening = launch { tablet.downloader.receive("ana") }

            phone.addWord("1")
            phone.upload()
            tablet.awaitTerms("Umweg")

            phone.vocabulary.updateWord("ana", word("1", term = "Haus", updatedAt = 2))
            phone.upload()
            tablet.awaitTerms("Haus")

            phone.delete("1")
            phone.upload()
            tablet.awaitTerms()

            listening.cancelAndJoin()
            assertEquals(emptyList<Throwable>(), tablet.reporter.reported)
        }

    @Test
    fun `lo que se hizo con la app cerrada aparece al abrirla, y lo ya recibido no se vuelve a pedir`() =
        twoDevices {
            phone.addWord("1")
            phone.upload()

            whileListening(tablet) { tablet.awaitTerms("Umweg") }
            phone.addWord("2", term = "Haus")
            phone.upload()
            whileListening(tablet) { tablet.awaitTerms("Haus", "Umweg") }

            assertNull(remote.wordCursors.first())
            assertNotNull(remote.wordCursors.last())
            assertEquals(listOf("1", "2"), remote.deliveredWords.getValue("tablet-1"))
        }

    @Test
    fun `una palabra recibida queda al dia, con sus formas normalizadas y su estado SRS`() =
        twoDevices {
            phone.addWord("1", term = "Übung")
            phone.review("r1", "1", at = 5)
            phone.upload()

            whileListening(tablet) { tablet.awaitTerms("Übung") }

            val sent = phone.stored("1")
            assertEquals(sent, tablet.stored("1"))
            assertEquals("ubung", sent?.searchTerm)
            assertEquals(1, sent?.reps)
            assertTrue(tablet.reviews("1").single().isSynced)
            assertNull(sent?.pendingRevision)
        }

    @Test
    fun `una palabra borrada en otro dispositivo no vuelve al deshacer un borrado de aqui`() =
        twoDevices {
            givenSharedWord()
            phone.delete("1")
            phone.upload()
            tablet.vocabulary.markForDeletion("ana", "1", Instant.ofEpochMilli(4))

            whileListening(tablet) { tablet.awaitStored("1") { it?.deletedAt != null } }
            tablet.vocabulary.undoDeletions("ana")

            assertNull(tablet.vocabulary.getWord("ana", "1"))
            assertEquals(emptyList<ReviewLogEntity>(), tablet.reviews("1"))
        }

    @Test
    fun `gana el borrado aunque aqui haya cambios mas nuevos sin subir`() =
        twoDevices {
            givenSharedWord()
            phone.delete("1")
            phone.upload()
            tablet.vocabulary.updateWord("ana", word("1", term = "Haus", updatedAt = 99))
            tablet.review("r9", "1", at = 99)

            whileListening(tablet) { tablet.awaitTerms() }

            assertNull(tablet.stored("1")?.pendingRevision)
            tablet.upload()
            assertEquals(emptyList<Throwable>(), tablet.reporter.reported)
        }

    @Test
    fun `un cambio de otro dispositivo no recupera lo que se ha borrado aqui`() =
        twoDevices {
            givenSharedWord()
            phone.vocabulary.updateWord("ana", word("1", term = "Haus", updatedAt = 99))
            phone.upload()
            tablet.delete("1")

            whileListening(tablet) { tablet.awaitStored("1") { it?.remoteRevision == phone.stored("1")?.remoteRevision } }

            assertNull(tablet.vocabulary.getWord("ana", "1"))
            // Se sube encima de lo recibido, así que se acepta y llega al otro.
            tablet.upload()
            whileListening(phone) { phone.awaitTerms() }
        }

    @Test
    fun `el borrado de una palabra que aqui no esta no deja nada`() =
        twoDevices {
            phone.addWord("1")
            phone.delete("1")
            phone.addWord("2")
            phone.upload()

            whileListening(tablet) { tablet.awaitTerms("Umweg") }

            assertNull(tablet.stored("1"))
        }

    @Test
    fun `M12b lo que se juega y se sube con la app abierta no se vuelve a descargar`() =
        twoDevices {
            whileListening(phone) {
                phone.addWord("1")
                phone.addWord("2", term = "Haus")
                phone.upload()
                phone.review("r1", "1", at = 5)
                phone.review("r2", "2", at = 6)
                phone.upload()

                // Lo de otro dispositivo sí llega, y después de lo anterior.
                tablet.addWord("3", term = "Baum")
                tablet.upload()
                phone.awaitTerms("Baum", "Haus", "Umweg")
            }

            assertEquals(listOf("3"), remote.deliveredWords.getValue("movil-1").distinct())
        }

    @Test
    fun `una edicion mas reciente de aqui se conserva y se vuelve a subir`() =
        twoDevices {
            givenSharedWord()
            phone.vocabulary.updateWord("ana", word("1", term = "Haus", updatedAt = 5))
            phone.upload()
            tablet.vocabulary.updateWord("ana", word("1", term = "Baum", updatedAt = 9))
            val before = tablet.stored("1")?.pendingRevision
            tablet.uploads.clear()

            whileListening(tablet) { tablet.await { tablet.uploads.scheduled.isNotEmpty() } }

            assertEquals("Baum", tablet.stored("1")?.term)
            assertNotEquals(before, tablet.stored("1")?.pendingRevision)
            tablet.upload()
            whileListening(phone) { phone.awaitTerms("Baum") }
            assertEquals(emptyList<Throwable>(), tablet.reporter.reported)
        }

    @Test
    fun `una edicion mas reciente de otro dispositivo sustituye a la de aqui`() =
        twoDevices {
            givenSharedWord()
            phone.vocabulary.updateWord("ana", word("1", term = "Haus", updatedAt = 9))
            phone.upload()
            tablet.vocabulary.updateWord("ana", word("1", term = "Baum", updatedAt = 5))

            whileListening(tablet) { tablet.awaitTerms("Haus") }

            assertNull(tablet.stored("1")?.pendingRevision)
            assertFalse(checkNotNull(tablet.stored("1")).isContentDirty)
        }

    @Test
    fun `los repasos de los dos dispositivos se unen y el estado SRS sale de todos`() =
        twoDevices {
            givenSharedWord()
            phone.review("r1", "1", at = DAY)
            phone.upload()
            tablet.review("r2", "1", at = 3 * DAY)

            whileListening(tablet) { tablet.await { tablet.reviews("1").size == 2 } }

            assertEquals(listOf("r1" to true, "r2" to false), tablet.reviews("1").map { it.id to it.isSynced })
            assertEquals(2, tablet.stored("1")?.reps)
            // Lo suyo sigue pendiente, y ahora se acepta.
            tablet.upload()
            whileListening(phone) { phone.await { phone.reviews("1").size == 2 } }
            assertEquals(tablet.stored("1"), phone.stored("1"))
        }

    @Test
    fun `una palabra de un idioma desconocido crea el idioma con sus fechas`() =
        twoDevices {
            remote.saveWord("tablet-1", remoteWord("1", languageCode = "fr", createdAt = 3, updatedAt = 7))

            whileListening(phone) { phone.awaitStored("1") { it != null } }

            assertEquals(
                StudyLanguageEntity("ana", "fr", addedAt = 3, updatedAt = 7, isDirty = false, isDownloaded = true),
                phone.database.studyLanguageDao().get("ana", "fr"),
            )
        }

    @Test
    fun `un idioma nuevo de otro dispositivo aparece, y sus palabras no le cambian las fechas`() =
        twoDevices {
            remote.saveWord("tablet-1", remoteWord("1", languageCode = "fr", createdAt = 3, updatedAt = 7))
            remote.saveLanguage("tablet-1", RemoteLanguage("fr", addedAt = 1, updatedAt = 2))

            whileListening(phone) { phone.awaitStored("1") { it != null } }

            assertEquals(
                StudyLanguageEntity("ana", "fr", addedAt = 1, updatedAt = 2, isDirty = false, isDownloaded = true),
                phone.database.studyLanguageDao().get("ana", "fr"),
            )
        }

    @Test
    fun `de un idioma elegido en los dos queda la eleccion mas reciente y el alta mas antigua`() =
        twoDevices {
            remote.saveLanguage("tablet-1", RemoteLanguage("de", addedAt = 0, updatedAt = 1))
            phone.database.studyLanguageDao().markSelected("ana", "de", 9)

            whileListening(phone) { phone.await { phone.uploads.scheduled.isNotEmpty() } }

            // En Firestore falta la elección de aquí.
            assertEquals(
                StudyLanguageEntity("ana", "de", addedAt = 0, updatedAt = 9, isDirty = true, isDownloaded = true),
                phone.database.studyLanguageDao().get("ana", "de"),
            )
        }

    @Test
    fun `si lo recibido puede estar incompleto se guarda, pero al volver se pide otra vez`() =
        twoDevices {
            remote.isUpToDate = false
            remote.saveWord("tablet-1", remoteWord("1"))
            // Sin saber si están todos los idiomas, las palabras esperan.
            whileListening(phone) { delay(50.milliseconds) }
            assertNull(phone.stored("1"))

            val listening =
                launch {
                    remote.isUpToDate = true
                    phone.downloader.receive("ana")
                }
            phone.awaitStored("1") { it != null }
            remote.isUpToDate = false
            val cursor =
                phone.database
                    .syncStateDao()
                    .get("ana")
                    ?.wordsCursor
            remote.saveWord("tablet-1", remoteWord("2"))
            phone.awaitStored("2") { it != null }
            listening.cancelAndJoin()

            assertNotNull(cursor)
            assertEquals(
                cursor,
                phone.database
                    .syncStateDao()
                    .get("ana")
                    ?.wordsCursor,
            )
        }

    @Test
    fun `sin cupo se vuelve a intentar`() =
        twoDevices {
            remote.saveWord("tablet-1", remoteWord("1"))
            remote.beforeListening = {
                remote.beforeListening = {}
                throw RemoteUnavailableException()
            }

            whileListening(phone) { phone.awaitTerms("Umweg") }

            assertEquals(emptyList<Throwable>(), phone.reporter.reported)
        }

    @Test
    fun `si Firestore no deja escuchar se informa y no se insiste`() =
        twoDevices {
            remote.beforeListening = { throw IllegalStateException() }

            withTimeout(10.seconds) { phone.downloader.receive("ana") }

            assertEquals(1, phone.reporter.reported.size)
        }

    /** Si no esperara, la confirmación de la subida dejaría como vigente una revisión que ya no lo es. */
    @Test
    fun `la respuesta de otro dispositivo a una subida espera a que se apunte la confirmacion`() =
        twoDevices {
            givenSharedWord()
            phone.vocabulary.updateWord("ana", word("1", term = "Haus", updatedAt = 5))
            val saved = CompletableDeferred<Unit>()
            val answer = CompletableDeferred<Unit>()
            whileListening(phone) {
                remote.afterSaving = {
                    remote.afterSaving = {}
                    saved.complete(Unit)
                    answer.await()
                }
                val upload = launch { phone.uploader.upload("ana") }
                saved.await()
                remote.saveWord("tablet-1", remoteWord("1", term = "Baum", updatedAt = 6))
                delay(100.milliseconds)
                answer.complete(Unit)
                upload.join()
                phone.awaitTerms("Baum")
            }

            assertEquals("remota-1", phone.stored("1")?.remoteRevision)
            assertNull(phone.stored("1")?.pendingRevision)
        }

    private fun twoDevices(test: suspend CoroutineScope.() -> Unit) =
        runBlocking {
            phone.signIn()
            tablet.signIn()
            withTimeout(30.seconds) { test() }
        }

    /** La misma palabra, ya sincronizada en los dos. */
    private suspend fun CoroutineScope.givenSharedWord() {
        phone.addWord("1")
        phone.upload()
        whileListening(tablet) { tablet.awaitTerms("Umweg") }
    }

    private suspend fun CoroutineScope.whileListening(
        device: Device,
        block: suspend () -> Unit,
    ) {
        val listening: Job = launch { device.downloader.receive("ana").also { awaitCancellation() } }
        block()
        listening.cancelAndJoin()
    }

    private fun word(
        id: String,
        term: String = "Umweg",
        updatedAt: Long = 1,
    ) = newWord(id, "de", term, "rodeo", null, Locale.forLanguageTag("es"), Instant.ofEpochMilli(1))
        .copy(updatedAt = Instant.ofEpochMilli(updatedAt))

    private fun remoteWord(
        id: String,
        languageCode: String = "de",
        term: String = "Umweg",
        createdAt: Long = 1,
        updatedAt: Long = 1,
    ) = RemoteWord(id, languageCode, term, "rodeo", null, createdAt, updatedAt, null, revision = "remota-$id", reviews = emptyList())

    private inner class Device(
        name: String,
    ) {
        private var lastId = 0
        private val idGenerator = { "$name-${++lastId}" }
        private val auth = FakeAuthClient().apply { currentUser.value = AuthUser("ana", isAnonymous = false) }
        private val syncLock = SyncLock()
        private val config = SyncConfig(firstRetryDelay = 1.milliseconds)
        private val scheduler = FsrsScheduler(SrsConfig())

        val database = inMemoryDatabase()
        val reporter = FakeErrorReporter()
        val uploads = CountingUploads()
        val vocabulary = RoomVocabularyRepository(database, database.wordDao(), database.reviewLogDao(), FakeUploadScheduler(), idGenerator)
        val uploader = Uploader(database, auth, remote, idGenerator, reporter, config, syncLock)
        val downloader =
            Downloader(
                database,
                remote,
                RemoteChangeMerger(database, scheduler, { Locale.forLanguageTag("es") }, idGenerator),
                syncLock,
                { uploads.schedule(it) },
                idGenerator,
                reporter,
                config,
                Dispatchers.Default,
            )

        /** El identificador del dispositivo es el primero que se genera: `movil-1`. */
        suspend fun signIn() {
            database.userDao().insert(UserEntity("ana", isGuest = false))
            uploader.upload("ana")
            database.studyLanguageDao().insert(
                StudyLanguageEntity("ana", "de", addedAt = 1, updatedAt = 1, isDirty = false, isDownloaded = true),
            )
        }

        suspend fun addWord(
            id: String,
            term: String = "Umweg",
        ) = vocabulary.addWord("ana", word(id, term))

        suspend fun review(
            id: String,
            wordId: String,
            at: Long,
        ) = vocabulary.addReviews(
            "ana",
            listOf(ReviewLog(id, wordId, Rating.GOOD, Instant.ofEpochMilli(at), GameMode.SURVIVAL)),
        ) { word, all ->
            scheduler.replay(word.createdAt, all)
        }

        suspend fun delete(id: String) {
            vocabulary.markForDeletion("ana", id, Instant.ofEpochMilli(3))
            vocabulary.confirmDeletions("ana", Instant.ofEpochMilli(3))
        }

        suspend fun upload() = assertEquals(UploadResult.DONE, uploader.upload("ana"))

        suspend fun stored(id: String): WordEntity? = database.wordDao().getStored("ana", id)

        suspend fun reviews(wordId: String) = database.reviewLogDao().getStored(wordId)

        suspend fun awaitStored(
            id: String,
            condition: suspend (WordEntity?) -> Boolean,
        ) = await { condition(stored(id)) }

        suspend fun await(condition: suspend () -> Boolean) =
            withTimeout(5.seconds) {
                while (!condition()) delay(5.milliseconds)
            }

        /** Lo que se ve en la lista de Vocabulario. */
        suspend fun awaitTerms(vararg terms: String) {
            withTimeout(5.seconds) {
                vocabulary.observeWords("ana", "de").first { words -> words.map { it.term }.sorted() == terms.toList() }
            }
        }
    }

    private class CountingUploads {
        val scheduled = mutableListOf<String>()

        fun schedule(userId: String) {
            scheduled += userId
        }

        fun clear() = scheduled.clear()
    }

    private companion object {
        const val DAY = 24 * 60 * 60 * 1_000L
    }
}
