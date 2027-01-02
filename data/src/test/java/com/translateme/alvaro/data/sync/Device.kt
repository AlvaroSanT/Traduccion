package com.translateme.alvaro.data.sync

import com.translateme.alvaro.data.account.AuthUser
import com.translateme.alvaro.data.account.FakeAuthClient
import com.translateme.alvaro.data.local.AppDatabase
import com.translateme.alvaro.data.local.StudyLanguageEntity
import com.translateme.alvaro.data.local.UserEntity
import com.translateme.alvaro.data.local.WordEntity
import com.translateme.alvaro.data.local.inMemoryDatabase
import com.translateme.alvaro.data.vocabulary.RoomVocabularyRepository
import com.translateme.alvaro.domain.common.FakeErrorReporter
import com.translateme.alvaro.domain.common.IdGenerator
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.domain.srs.FsrsScheduler
import com.translateme.alvaro.domain.srs.Rating
import com.translateme.alvaro.domain.srs.ReviewLog
import com.translateme.alvaro.domain.srs.SrsConfig
import com.translateme.alvaro.domain.srs.replay
import com.translateme.alvaro.domain.sync.FakeUploadScheduler
import com.translateme.alvaro.domain.vocabulary.newWord
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import java.time.Instant
import java.util.Locale
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Un dispositivo con sesión en la cuenta `ana`, que comparte [remote] con los demás. */
internal class Device(
    name: String,
    remote: RemoteStore,
) {
    private var lastId = 0
    private val idGenerator = { "$name-${++lastId}" }
    private val auth = FakeAuthClient().apply { currentUser.value = AuthUser("ana", isAnonymous = false) }
    private val syncLock = SyncLock()
    private val config = SyncConfig(firstRetryDelay = 1.milliseconds)
    private val scheduler = FsrsScheduler(SrsConfig())

    val database = inMemoryDatabase()
    private val merger = testMerger(database, idGenerator)
    val reporter = FakeErrorReporter()
    val uploads = CountingUploads()
    val vocabulary = RoomVocabularyRepository(database, database.wordDao(), database.reviewLogDao(), FakeUploadScheduler(), idGenerator)
    val uploader = Uploader(database, auth, remote, merger, idGenerator, reporter, config, syncLock)
    val downloader =
        Downloader(
            database,
            remote,
            merger,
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
        rating: Rating = Rating.GOOD,
    ) = vocabulary.addReviews(
        "ana",
        listOf(ReviewLog(id, wordId, rating, Instant.ofEpochMilli(at), GameMode.SURVIVAL)),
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

/** Combina como en la app, con el móvil en español. */
internal fun testMerger(
    database: AppDatabase,
    idGenerator: IdGenerator = IdGenerator { "combinada" },
) = RemoteChangeMerger(database, FsrsScheduler(SrsConfig()), { Locale.forLanguageTag("es") }, idGenerator)

internal class CountingUploads {
    val scheduled = mutableListOf<String>()

    fun schedule(userId: String) {
        scheduled += userId
    }

    fun clear() = scheduled.clear()
}

/** Con la app abierta en [device] mientras dura [block]. */
internal suspend fun CoroutineScope.whileListening(
    device: Device,
    block: suspend () -> Unit,
) {
    val listening = launch { device.downloader.receive("ana").also { awaitCancellation() } }
    block()
    listening.cancelAndJoin()
}

internal fun word(
    id: String,
    term: String = "Umweg",
    updatedAt: Long = 1,
) = newWord(id, "de", term, "rodeo", null, Locale.forLanguageTag("es"), Instant.ofEpochMilli(1))
    .copy(updatedAt = Instant.ofEpochMilli(updatedAt))
