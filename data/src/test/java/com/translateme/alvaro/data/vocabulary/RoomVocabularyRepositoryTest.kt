package com.translateme.alvaro.data.vocabulary

import com.translateme.alvaro.data.local.StudyLanguageEntity
import com.translateme.alvaro.data.local.UserEntity
import com.translateme.alvaro.data.local.inMemoryDatabase
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import com.translateme.alvaro.domain.vocabulary.VocabularyRepositoryContract
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RoomVocabularyRepositoryTest : VocabularyRepositoryContract() {
    private val database = inMemoryDatabase()
    private val createdUsers = mutableSetOf<String>()
    private var lastRevision = 0

    override val repository: VocabularyRepository =
        RoomVocabularyRepository(database.wordDao()) { "revision-${++lastRevision}" }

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
