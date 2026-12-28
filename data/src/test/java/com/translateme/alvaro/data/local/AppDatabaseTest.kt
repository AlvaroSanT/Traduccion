package com.translateme.alvaro.data.local

import androidx.room3.useReaderConnection
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.domain.srs.FsrsState
import com.translateme.alvaro.domain.srs.Rating
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private val TABLES = listOf("users", "study_languages", "words", "review_logs", "sync_state")

@RunWith(RobolectricTestRunner::class)
class AppDatabaseTest {
    private val database = inMemoryDatabase()

    @After
    fun tearDown() = database.close()

    @Test
    fun `M1 los idiomas, palabras y repasos de un usuario nunca aparecen en las consultas de otro`() =
        runTest {
            insertUserWithData("ana")
            insertUserWithData("luis")

            assertEquals(listOf(language("ana")), database.studyLanguageDao().observeAll("ana").first())
            assertEquals(listOf(word("ana")), database.wordDao().observeAll("ana", "de").first())
            assertNull(database.wordDao().get("ana", word("luis").id))
            assertEquals(listOf(review("ana")), database.reviewLogDao().getForWord("ana", word("ana").id))
            assertEquals(emptyList<ReviewLogEntity>(), database.reviewLogDao().getForWord("ana", word("luis").id))
            assertEquals(syncState("ana"), database.syncStateDao().get("ana"))
        }

    @Test
    fun `borrar la fila de un usuario borra todo lo suyo y nada de los demás`() =
        runTest {
            insertUserWithData("ana")
            insertUserWithData("luis")
            assertEquals(TABLES.associateWith { 2L }, rowCounts())

            database.userDao().delete("ana")

            assertEquals(TABLES.associateWith { 1L }, rowCounts())
            assertEquals(listOf(word("luis")), database.wordDao().observeAll("luis", "de").first())

            database.userDao().delete("luis")

            assertEquals(TABLES.associateWith { 0L }, rowCounts())
        }

    @Test
    fun `las palabras borradas o pendientes de borrar no aparecen`() =
        runTest {
            insertUserWithData("ana")
            database.wordDao().insert(word("ana").copy(id = "borrada", deletedAt = 5))
            database.wordDao().insert(word("ana").copy(id = "pendiente", pendingDeletionAt = 5))
            database.reviewLogDao().insert(review("ana").copy(id = "r-pendiente", wordId = "pendiente"))

            assertEquals(listOf(word("ana")), database.wordDao().observeAll("ana", "de").first())
            assertNull(database.wordDao().get("ana", "borrada"))
            assertNull(database.wordDao().get("ana", "pendiente"))
            assertEquals(emptyList<ReviewLogEntity>(), database.reviewLogDao().getForWord("ana", "pendiente"))
        }

    private suspend fun insertUserWithData(userId: String) {
        database.userDao().insert(UserEntity(id = userId, isGuest = false))
        database.studyLanguageDao().insert(language(userId))
        database.wordDao().insert(word(userId))
        database.reviewLogDao().insert(review(userId))
        database.syncStateDao().insert(syncState(userId))
    }

    private suspend fun rowCounts(): Map<String, Long> =
        TABLES.associateWith { table ->
            database.useReaderConnection { connection ->
                connection.usePrepared("SELECT COUNT(*) FROM $table") { statement ->
                    statement.step()
                    statement.getLong(0)
                }
            }
        }

    private fun language(userId: String) =
        StudyLanguageEntity(
            userId = userId,
            languageCode = "de",
            addedAt = 1,
            updatedAt = 2,
            isDirty = true,
            isDownloaded = true,
        )

    private fun word(userId: String) =
        WordEntity(
            id = "palabra-$userId",
            userId = userId,
            languageCode = "de",
            term = "Umweg",
            normalizedTerm = "umweg",
            searchTerm = "umweg",
            translation = "rodeo",
            normalizedTranslation = "rodeo",
            partOfSpeech = null,
            createdAt = 1,
            updatedAt = 1,
            deletedAt = null,
            pendingDeletionAt = null,
            isContentDirty = true,
            remoteRevision = null,
            pendingRevision = "revision",
            due = 1,
            lastReviewAt = null,
            stability = 0.0,
            difficulty = 0.0,
            reps = 0,
            lapses = 0,
            fsrsState = FsrsState.NEW,
        )

    private fun review(userId: String) =
        ReviewLogEntity(
            id = "repaso-$userId",
            wordId = "palabra-$userId",
            rating = Rating.GOOD,
            reviewedAt = 3,
            gameMode = GameMode.SURVIVAL,
            isSynced = false,
        )

    private fun syncState(userId: String) =
        SyncStateEntity(userId = userId, deviceId = "dispositivo", wordsCursor = null, languagesCursor = null)
}
