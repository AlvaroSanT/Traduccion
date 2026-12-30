package com.translateme.alvaro.data.vocabulary

import androidx.room3.useReaderConnection
import androidx.sqlite.SQLiteStatement
import com.translateme.alvaro.data.local.StudyLanguageEntity
import com.translateme.alvaro.data.local.UserEntity
import com.translateme.alvaro.data.local.WordEntity
import com.translateme.alvaro.data.local.inMemoryDatabase
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.domain.srs.FsrsState
import com.translateme.alvaro.domain.srs.Rating
import com.translateme.alvaro.domain.srs.ReviewLog
import com.translateme.alvaro.domain.sync.FakeUploadScheduler
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import com.translateme.alvaro.domain.vocabulary.VocabularyRepositoryContract
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
class RoomVocabularyRepositoryTest : VocabularyRepositoryContract() {
    private val database = inMemoryDatabase()
    private val createdUsers = mutableSetOf<String>()
    private var lastRevision = 0
    private val uploads = FakeUploadScheduler()

    override val repository: VocabularyRepository =
        RoomVocabularyRepository(database, database.wordDao(), database.reviewLogDao(), uploads) { "revision-${++lastRevision}" }

    @After
    fun tearDown() = database.close()

    @Test
    fun `una palabra nueva queda marcada para subir`() =
        runTest {
            givenStudyLanguage("ana", "de")
            repository.addWord("ana", word(id = "1"))

            val saved = checkNotNull(database.wordDao().get("ana", "1"))

            assertTrue(saved.isContentDirty)
            assertEquals("revision-1", saved.pendingRevision)
            assertNull(saved.remoteRevision)
        }

    @Test
    fun `cada cambio que hay que subir pide la subida`() =
        runTest {
            givenStudyLanguage("ana", "de")
            val changes =
                listOf<suspend () -> Unit>(
                    { repository.addWord("ana", word(id = "1")) },
                    { repository.updateWord("ana", word(id = "1", term = "Haus")) },
                    { repository.addReviews("ana", listOf(review("r1", "1"))) { word, _ -> word.srs } },
                    // Lo que tuviera sin subir ha esperado a que se decidiera el borrado.
                    { repository.undoDeletions("ana") },
                    { repository.confirmDeletions("ana", deletedAt) },
                    { repository.deleteVocabulary("ana", "de", deletedAt) },
                )

            changes.forEachIndexed { index, change ->
                change()
                assertEquals("Cambio $index", List(index + 1) { "ana" }, uploads.scheduled)
            }
        }

    @Test
    fun `mientras el borrado se puede deshacer no se pide ninguna subida`() =
        runTest {
            givenSyncedWord("1")
            val before = uploads.scheduled.size

            repository.markForDeletion("ana", "1", deletedAt)

            assertEquals(before, uploads.scheduled.size)
        }

    @Test
    fun `un repaso nuevo queda marcado para subir, sin marcar el contenido`() =
        runTest {
            givenSyncedWord("1")

            repository.addReviews("ana", listOf(review("r1", "1"))) { word, _ -> word.srs.copy(reps = 1) }

            val word = checkNotNull(database.wordDao().get("ana", "1"))
            assertEquals("revision-2", word.pendingRevision)
            assertEquals("subida", word.remoteRevision)
            assertFalse(word.isContentDirty)
            assertFalse(
                database
                    .reviewLogDao()
                    .getForWord("ana", "1")
                    .single()
                    .isSynced,
            )
        }

    @Test
    fun `D2 repetir un repaso no vuelve a marcar la palabra para subir`() =
        runTest {
            givenSyncedWord("1")
            repository.addReviews("ana", listOf(review("r1", "1"))) { word, _ -> word.srs }
            val saved = checkNotNull(database.wordDao().get("ana", "1"))

            repository.addReviews("ana", listOf(review("r1", "1"))) { word, _ -> word.srs }

            assertEquals("revision-2", saved.pendingRevision)
            assertEquals(saved, database.wordDao().get("ana", "1"))
        }

    @Test
    fun `una palabra editada queda marcada para subir`() =
        runTest {
            givenSyncedWord("1")

            repository.updateWord("ana", word(id = "1", term = "Haus"))

            val word = checkNotNull(database.wordDao().get("ana", "1"))
            assertTrue(word.isContentDirty)
            assertEquals("revision-2", word.pendingRevision)
            assertEquals("subida", word.remoteRevision)
        }

    @Test
    fun `una palabra borrada o pendiente de borrar no se edita`() =
        runTest {
            givenSyncedWord("1")
            val saved = checkNotNull(database.wordDao().get("ana", "1"))
            database.wordDao().insert(saved.copy(id = "borrada", deletedAt = 5))
            database.wordDao().insert(saved.copy(id = "pendiente", pendingDeletionAt = 5))

            assertFalse(repository.updateWord("ana", word(id = "borrada", term = "Haus")))
            assertFalse(repository.updateWord("ana", word(id = "pendiente", term = "Haus")))
        }

    @Test
    fun `D3 una palabra borrada o pendiente de borrar no recibe repasos`() =
        runTest {
            givenSyncedWord("1")
            val saved = checkNotNull(database.wordDao().get("ana", "1"))
            database.wordDao().insert(saved.copy(id = "borrada", deletedAt = 5))
            database.wordDao().insert(saved.copy(id = "pendiente", pendingDeletionAt = 5))

            repository.addReviews(
                "ana",
                listOf(review("r1", "borrada"), review("r2", "pendiente"), review("r3", "1")),
            ) { word, _ -> word.srs }

            assertEquals(listOf("r3"), savedReviews("ana", "1").map { it.id })
            // Al deshacer el borrado se vería cualquier repaso guardado.
            database.wordDao().update(saved.copy(id = "borrada"))
            database.wordDao().update(saved.copy(id = "pendiente"))
            assertEquals(emptyList<ReviewLog>(), savedReviews("ana", "borrada"))
            assertEquals(emptyList<ReviewLog>(), savedReviews("ana", "pendiente"))
        }

    @Test
    fun `las palabras borradas o pendientes de borrar no son candidatas`() =
        runTest {
            givenStudyLanguage("ana", "de")
            repository.addWord("ana", word(id = "1"))
            val saved = checkNotNull(database.wordDao().get("ana", "1"))
            database.wordDao().insert(saved.copy(id = "borrada", deletedAt = 5))
            database.wordDao().insert(saved.copy(id = "pendiente", pendingDeletionAt = 5))

            assertEquals(listOf("1"), repository.getQueueCandidates("ana", "de").map { it.word.id })
        }

    @Test
    fun `mientras se puede deshacer no se marca nada para subir, y al deshacer queda igual que antes`() =
        runTest {
            givenSyncedWord("1")
            val saved = checkNotNull(database.wordDao().get("ana", "1"))

            repository.markForDeletion("ana", "1", deletedAt)
            assertEquals(saved.copy(pendingDeletionAt = deletedAt.toEpochMilli()), rawWord("1"))

            repository.undoDeletions("ana")
            assertEquals(saved, rawWord("1"))
        }

    @Test
    fun `M11 un borrado definitivo deja la palabra sin textos ni repasos y marcada para subir`() =
        runTest {
            givenSyncedWord("1")
            givenSyncedWord("2")
            repository.addReviews("ana", listOf(review("r1", "1"), review("r2", "2"))) { word, _ -> word.srs }
            val saved = checkNotNull(rawWord("1"))
            listOf("1", "2").forEach { repository.markForDeletion("ana", it, deletedAt.minusSeconds(5)) }

            // Como tras morir el proceso: otro repositorio sobre la misma base de datos.
            val afterRestart =
                RoomVocabularyRepository(database, database.wordDao(), database.reviewLogDao(), uploads) { "nueva-${++lastRevision}" }
            afterRestart.confirmDeletions("ana", deletedAt)

            val tombstone = checkNotNull(rawWord("1"))
            assertEquals(
                saved.copy(
                    term = "",
                    normalizedTerm = "",
                    searchTerm = "",
                    translation = "",
                    normalizedTranslation = "",
                    partOfSpeech = null,
                    updatedAt = deletedAt.toEpochMilli(),
                    deletedAt = deletedAt.toEpochMilli(),
                    isContentDirty = true,
                    pendingRevision = tombstone.pendingRevision,
                ),
                tombstone,
            )
            assertEquals("subida", tombstone.remoteRevision)
            assertTrue(tombstone.pendingRevision.orEmpty().startsWith("nueva-"))
            assertNotEquals(tombstone.pendingRevision, rawWord("2")?.pendingRevision)
            // `getForWord` no devuelve los repasos de las borradas.
            database.wordDao().update(saved)
            assertEquals(emptyList<ReviewLog>(), savedReviews("ana", "1"))
        }

    @Test
    fun `las palabras de un invitado se borran del todo`() =
        runTest {
            database.userDao().insert(UserEntity("ana", isGuest = true))
            createdUsers += "ana"
            givenStudyLanguage("ana", "de")
            listOf("1", "2").forEach { repository.addWord("ana", word(id = it)) }
            repository.addReviews("ana", listOf(review("r1", "1"))) { word, _ -> word.srs }
            repository.markForDeletion("ana", "1", deletedAt)

            repository.confirmDeletions("ana", deletedAt)

            assertNull(rawWord("1"))
            assertEquals(word(id = "2"), repository.getWord("ana", "2"))
        }

    @Test
    fun `una pendiente que se borra en otro dispositivo ni se recupera ni se vuelve a subir`() =
        runTest {
            givenSyncedWord("1")
            repository.markForDeletion("ana", "1", deletedAt)
            val remote = checkNotNull(rawWord("1")).copy(term = "", deletedAt = 5)
            database.wordDao().update(remote)

            assertEquals(0, repository.observePendingDeletionCount("ana").first())
            repository.undoDeletions("ana")
            assertNull(repository.getWord("ana", "1"))
            repository.confirmDeletions("ana", deletedAt)

            assertEquals(5L, rawWord("1")?.deletedAt)
            assertNull(rawWord("1")?.pendingRevision)
        }

    @Test
    fun `borrar un vocabulario deja cada palabra sin textos ni repasos y marcada para subir`() =
        runTest {
            listOf("1", "2").forEach { givenSyncedWord(it) }
            repository.addReviews("ana", listOf(review("r1", "1"))) { word, _ -> word.srs }
            val saved = checkNotNull(rawWord("1"))

            repository.deleteVocabulary("ana", "de", deletedAt)

            val tombstones = listOf("1", "2").map { checkNotNull(rawWord(it)) }
            tombstones.forEach {
                assertEquals("", it.term + it.normalizedTerm + it.searchTerm + it.translation + it.normalizedTranslation)
                assertNull(it.partOfSpeech)
                assertEquals(deletedAt.toEpochMilli(), it.deletedAt)
                assertEquals(deletedAt.toEpochMilli(), it.updatedAt)
                assertTrue(it.isContentDirty)
                assertEquals("subida", it.remoteRevision)
            }
            assertNotEquals(saved.pendingRevision, tombstones[0].pendingRevision)
            assertEquals(2, tombstones.mapNotNull { it.pendingRevision }.distinct().size)
            // `getForWord` no devuelve los repasos de las borradas.
            database.wordDao().update(saved)
            assertEquals(emptyList<ReviewLog>(), savedReviews("ana", "1"))
        }

    @Test
    fun `borrar un vocabulario no vuelve a subir lo que ya estaba borrado`() =
        runTest {
            givenSyncedWord("1")
            val deleted = checkNotNull(rawWord("1")).copy(term = "", deletedAt = 5)
            database.wordDao().update(deleted)

            repository.deleteVocabulary("ana", "de", deletedAt)

            assertEquals(deleted, rawWord("1"))
        }

    @Test
    fun `el vocabulario de un invitado se borra del todo, y solo el de ese idioma`() =
        runTest {
            database.userDao().insert(UserEntity("ana", isGuest = true))
            createdUsers += "ana"
            givenStudyLanguage("ana", "de")
            givenStudyLanguage("ana", "fr")
            repository.addWord("ana", word(id = "1"))
            repository.addWord("ana", word(id = "2", languageCode = "fr"))
            repository.addReviews("ana", listOf(review("r1", "1"))) { word, _ -> word.srs }

            repository.deleteVocabulary("ana", "de", deletedAt)

            assertNull(rawWord("1"))
            assertEquals(word(id = "2", languageCode = "fr"), repository.getWord("ana", "2"))
        }

    private val deletedAt = Instant.parse("2026-01-06T10:00:00Z")

    /** La fila tal cual, también si está borrada. */
    private suspend fun rawWord(id: String): WordEntity? =
        database.useReaderConnection { connection ->
            connection.usePrepared("SELECT * FROM words WHERE id = '$id'") { if (it.step()) it.toWord() else null }
        }

    private fun SQLiteStatement.toWord(): WordEntity {
        val columns = List(getColumnCount()) { getColumnName(it) }

        fun text(name: String) = columns.indexOf(name).let { if (isNull(it)) null else getText(it) }

        fun long(name: String) = text(name)?.toLong()
        return WordEntity(
            id = checkNotNull(text("id")),
            userId = checkNotNull(text("userId")),
            languageCode = checkNotNull(text("languageCode")),
            term = checkNotNull(text("term")),
            normalizedTerm = checkNotNull(text("normalizedTerm")),
            searchTerm = checkNotNull(text("searchTerm")),
            translation = checkNotNull(text("translation")),
            normalizedTranslation = checkNotNull(text("normalizedTranslation")),
            partOfSpeech = text("partOfSpeech")?.let(PartOfSpeech::valueOf),
            createdAt = checkNotNull(long("createdAt")),
            updatedAt = checkNotNull(long("updatedAt")),
            deletedAt = long("deletedAt"),
            pendingDeletionAt = long("pendingDeletionAt"),
            isContentDirty = long("isContentDirty") == 1L,
            remoteRevision = text("remoteRevision"),
            pendingRevision = text("pendingRevision"),
            due = checkNotNull(long("due")),
            lastReviewAt = long("lastReviewAt"),
            stability = checkNotNull(text("stability")).toDouble(),
            difficulty = checkNotNull(text("difficulty")).toDouble(),
            reps = checkNotNull(long("reps")).toInt(),
            lapses = checkNotNull(long("lapses")).toInt(),
            fsrsState = FsrsState.valueOf(checkNotNull(text("fsrsState"))),
        )
    }

    /** Una palabra de Ana que ya está en la nube, sin nada pendiente. */
    private suspend fun givenSyncedWord(id: String) {
        givenStudyLanguage("ana", "de")
        repository.addWord("ana", word(id = id))
        val word = checkNotNull(database.wordDao().get("ana", id))
        database.wordDao().update(word.copy(isContentDirty = false, remoteRevision = "subida", pendingRevision = null))
    }

    private fun review(
        id: String,
        wordId: String,
    ) = ReviewLog(id, wordId, Rating.GOOD, Instant.parse("2026-01-03T10:00:00Z"), GameMode.SURVIVAL)

    override suspend fun savedReviews(
        userId: String,
        wordId: String,
    ): List<ReviewLog> =
        database.reviewLogDao().getForWord(userId, wordId).map {
            ReviewLog(it.id, it.wordId, it.rating, Instant.ofEpochMilli(it.reviewedAt), it.gameMode)
        }

    override suspend fun givenStudyLanguage(
        userId: String,
        languageCode: String,
    ) {
        if (createdUsers.add(userId)) database.userDao().insert(UserEntity(userId, isGuest = false))
        database.studyLanguageDao().insertIfMissing(
            StudyLanguageEntity(
                userId = userId,
                languageCode = languageCode,
                addedAt = 1,
                updatedAt = 1,
                isDirty = true,
                isDownloaded = true,
            ),
        )
    }
}
