package com.translateme.alvaro.data.vocabulary

import com.translateme.alvaro.data.local.StudyLanguageEntity
import com.translateme.alvaro.data.local.UserEntity
import com.translateme.alvaro.data.local.inMemoryDatabase
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.domain.srs.Rating
import com.translateme.alvaro.domain.srs.ReviewLog
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import com.translateme.alvaro.domain.vocabulary.VocabularyRepositoryContract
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

@RunWith(RobolectricTestRunner::class)
class RoomVocabularyRepositoryTest : VocabularyRepositoryContract() {
    private val database = inMemoryDatabase()
    private val createdUsers = mutableSetOf<String>()
    private var lastRevision = 0

    override val repository: VocabularyRepository =
        RoomVocabularyRepository(database, database.wordDao(), database.reviewLogDao()) { "revision-${++lastRevision}" }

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
        database.studyLanguageDao().insert(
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
