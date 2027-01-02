package com.translateme.alvaro.data.language

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.translateme.alvaro.data.local.StudyLanguageEntity
import com.translateme.alvaro.data.local.UserEntity
import com.translateme.alvaro.data.local.inMemoryDatabase
import com.translateme.alvaro.data.vocabulary.RoomVocabularyRepository
import com.translateme.alvaro.domain.language.StudyLanguage
import com.translateme.alvaro.domain.sync.FakeUploadScheduler
import com.translateme.alvaro.domain.vocabulary.newWord
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
class RoomLanguageRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val database = inMemoryDatabase()
    private val uploads = FakeUploadScheduler()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var repository: RoomLanguageRepository

    @Before
    fun setUp() =
        runTest {
            val preferences = PreferenceDataStoreFactory.create(scope = scope) { folder.root.resolve("test.preferences_pb") }
            repository = RoomLanguageRepository(database.studyLanguageDao(), preferences, uploads)
            listOf("ana", "luis").forEach { database.userDao().insert(UserEntity(it, isGuest = true)) }
        }

    @After
    fun tearDown() {
        scope.cancel()
        database.close()
    }

    @Test
    fun `al principio no hay idioma activo`() =
        runTest {
            assertNull(repository.observeActiveLanguage("ana").first())
        }

    @Test
    fun `elegir un idioma lo crea pendiente de subir y pasa a ser el activo`() =
        runTest {
            repository.selectLanguage("ana", "de", Instant.ofEpochMilli(5))

            assertEquals("de", repository.observeActiveLanguage("ana").first())
            assertEquals(listOf(language("de", addedAt = 5, updatedAt = 5)), saved("ana"))
            assertEquals(listOf("ana"), uploads.scheduled)
        }

    @Test
    fun `volver a elegir un idioma conserva cuando se creo`() =
        runTest {
            database.studyLanguageDao().insert(language("de", addedAt = 1, updatedAt = 1).copy(isDirty = false))

            repository.selectLanguage("ana", "de", Instant.ofEpochMilli(5))

            assertEquals(listOf(language("de", addedAt = 1, updatedAt = 5)), saved("ana"))
        }

    @Test
    fun `activar un idioma de la cuenta no cuenta como elegirlo ahora`() =
        runTest {
            val downloaded = language("de", addedAt = 1, updatedAt = 1).copy(isDirty = false)
            database.studyLanguageDao().insert(downloaded)

            repository.setActiveLanguage("ana", "de")

            assertEquals("de", repository.observeActiveLanguage("ana").first())
            assertEquals(listOf(downloaded), saved("ana"))
            assertEquals(emptyList<String>(), uploads.scheduled)
        }

    @Test
    fun `M1 el idioma activo de un usuario no vale para otro`() =
        runTest {
            database.studyLanguageDao().insert(language("de", addedAt = 1, updatedAt = 1).copy(userId = "luis"))

            repository.selectLanguage("ana", "de", Instant.ofEpochMilli(5))

            assertNull(repository.observeActiveLanguage("luis").first())
            assertEquals(1L, saved("luis").single().updatedAt)
        }

    @Test
    fun `un idioma sin descargar o que ya no esta en Room no cuenta como activo`() =
        runTest {
            database.studyLanguageDao().insert(language("de", addedAt = 1, updatedAt = 1).copy(isDownloaded = false))
            repository.selectLanguage("ana", "de", Instant.ofEpochMilli(5))
            assertNull(repository.observeActiveLanguage("ana").first())

            repository.selectLanguage("ana", "fr", Instant.ofEpochMilli(6))
            assertEquals("fr", repository.observeActiveLanguage("ana").first())

            database.userDao().delete("ana")
            assertNull(repository.observeActiveLanguage("ana").first())
        }

    @Test
    fun `los idiomas de estudio llevan sus palabras sin borrar y cual es el activo`() =
        runTest {
            repository.selectLanguage("ana", "de", Instant.ofEpochMilli(1))
            repository.selectLanguage("ana", "fr", Instant.ofEpochMilli(2))
            val words = RoomVocabularyRepository(database, database.wordDao(), database.reviewLogDao(), uploads) { "revision" }
            listOf("1", "2", "3").forEach { words.addWord("ana", word(it)) }
            words.markForDeletion("ana", "3", Instant.ofEpochMilli(3))

            assertEquals(
                setOf(StudyLanguage("de", 2, isActive = false), StudyLanguage("fr", 0, isActive = true)),
                repository.observeStudyLanguages("ana").first().toSet(),
            )
        }

    @Test
    fun `M1 los idiomas de estudio y las palabras de un usuario no se mezclan con los de otro`() =
        runTest {
            repository.selectLanguage("luis", "de", Instant.ofEpochMilli(1))
            repository.selectLanguage("ana", "de", Instant.ofEpochMilli(2))
            RoomVocabularyRepository(
                database,
                database.wordDao(),
                database.reviewLogDao(),
                uploads,
            ) { "revision" }.addWord("ana", word("1"))

            assertEquals(listOf(StudyLanguage("de", 1, isActive = true)), repository.observeStudyLanguages("ana").first())
            assertEquals(listOf(StudyLanguage("de", 0, isActive = false)), repository.observeStudyLanguages("luis").first())
        }

    private fun word(id: String) = newWord(id, "de", "término $id", "traducción", null, Locale.forLanguageTag("es"), Instant.EPOCH)

    private suspend fun saved(userId: String) = database.studyLanguageDao().observeAll(userId).first()

    private fun language(
        code: String,
        addedAt: Long,
        updatedAt: Long,
    ) = StudyLanguageEntity("ana", code, addedAt, updatedAt, isDirty = true, isDownloaded = true)
}
