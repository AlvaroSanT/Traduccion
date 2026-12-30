package com.translateme.alvaro.data.sync

import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.translateme.alvaro.data.local.ReviewLogEntity
import com.translateme.alvaro.data.local.StudyLanguageEntity
import com.translateme.alvaro.data.vocabulary.toNewEntity
import com.translateme.alvaro.data.vocabulary.toTombstone
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.domain.srs.Rating
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech
import com.translateme.alvaro.domain.vocabulary.newWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import java.util.Locale

/** Los documentos que aceptan `firebase/firestore.rules`. */
@RunWith(RobolectricTestRunner::class)
class FirestoreMapperTest {
    private val newWord =
        newWord("1", "de", "Umweg", "rodeo", PartOfSpeech.NOUN, Locale.forLanguageTag("es"), Instant.ofEpochMilli(1_500))
            .toNewEntity("ana", pendingRevision = "r2")
    private val savedWord = newWord.copy(remoteRevision = "r1")
    private val review = ReviewLogEntity("a", "1", Rating.GOOD, reviewedAt = 2_000, GameMode.SURVIVAL, isSynced = false)

    private val content =
        mapOf(
            "languageCode" to "de",
            "term" to "Umweg",
            "translation" to "rodeo",
            "partOfSpeech" to "NOUN",
            "createdAt" to Timestamp(1, 500_000_000),
            "updatedAt" to Timestamp(1, 500_000_000),
            "deletedAt" to null,
        )

    private fun revision(base: String?) =
        mapOf("syncedAt" to FieldValue.serverTimestamp(), "deviceId" to "movil", "revision" to "r2", "baseRevision" to base)

    @Test
    fun `un idioma`() {
        val language = StudyLanguageEntity("ana", "de", addedAt = 1_000, updatedAt = 2_000, isDirty = true, isDownloaded = true)

        assertEquals(
            mapOf(
                "addedAt" to Timestamp(1, 0),
                "updatedAt" to Timestamp(2, 0),
                "syncedAt" to FieldValue.serverTimestamp(),
                "deviceId" to "movil",
            ),
            language.toFirestore("movil"),
        )
    }

    @Test
    fun `una palabra nueva lleva todos los campos, tambien los nulos y los repasos vacios`() {
        assertEquals(
            content + revision(base = null) + ("reviews" to emptyList<Any>()),
            WordUpload(newWord, emptyList()).toFirestore("movil"),
        )
    }

    @Test
    fun `una palabra nueva con repasos los lleva desde el principio`() {
        val fields = WordUpload(newWord, listOf(review)).toFirestore("movil")

        assertEquals(content + revision(base = null), fields - "reviews")
        assertAddsReviews(fields)
    }

    @Test
    fun `una edicion no toca los repasos que ya hay`() {
        assertEquals(content + revision(base = "r1"), WordUpload(savedWord, emptyList()).toFirestore("movil"))
    }

    @Test
    fun `si solo hay repasos no va el contenido`() {
        val fields = WordUpload(savedWord.copy(isContentDirty = false), listOf(review)).toFirestore("movil")

        assertEquals(revision(base = "r1"), fields - "reviews")
        assertAddsReviews(fields)
    }

    @Test
    fun `un repaso`() {
        assertEquals(
            mapOf("id" to "a", "rating" to "GOOD", "at" to Timestamp(2, 0), "mode" to "SURVIVAL"),
            review.toFirestore(),
        )
    }

    @Test
    fun `un borrado va sin textos, sin tipo y con los repasos vacios`() {
        val upload = WordUpload(savedWord.toTombstone(deletedAt = 3_000, pendingRevision = "r2"), emptyList())
        val deleted =
            mapOf(
                "term" to "",
                "translation" to "",
                "partOfSpeech" to null,
                "updatedAt" to Timestamp(3, 0),
                "deletedAt" to Timestamp(3, 0),
                "reviews" to emptyList<Any>(),
            )

        assertEquals(content + deleted + revision(base = "r1"), upload.toFirestore("movil"))
    }

    @Test
    fun `leer un idioma`() {
        val fields =
            mapOf(
                "addedAt" to Timestamp(1, 0),
                "updatedAt" to Timestamp(2, 0),
                "syncedAt" to Timestamp(3, 0),
                "deviceId" to "tablet",
            )

        assertEquals(RemoteLanguage("de", addedAt = 1_000, updatedAt = 2_000), remoteLanguage("de", fields))
    }

    @Test
    fun `leer una palabra con sus repasos, que ya estan subidos`() {
        val fields = content + revision(base = "r1") + ("reviews" to listOf(review.toFirestore()))

        assertEquals(
            RemoteWord(
                id = "1",
                languageCode = "de",
                term = "Umweg",
                translation = "rodeo",
                partOfSpeech = PartOfSpeech.NOUN,
                createdAt = 1_500,
                updatedAt = 1_500,
                deletedAt = null,
                revision = "r2",
                reviews = listOf(review.copy(isSynced = true)),
            ),
            remoteWord("1", fields),
        )
    }

    @Test
    fun `leer un borrado`() {
        val upload = WordUpload(savedWord.toTombstone(deletedAt = 3_000, pendingRevision = "r2"), emptyList())

        val word = remoteWord("1", upload.toFirestore("movil"))

        assertEquals(3_000L, word.deletedAt)
        assertEquals("", word.term)
        assertNull(word.partOfSpeech)
        assertEquals(emptyList<ReviewLogEntity>(), word.reviews)
    }

    @Test
    fun `los microsegundos del cursor no se pierden`() {
        val syncedAt = Timestamp(1_800_000_000, 123_456_000)

        assertEquals(1_800_000_000_123_456, syncedAt.toMicros())
        assertEquals(syncedAt, timestampOfMicros(1_800_000_000_123_456))
    }

    /** Dos `arrayUnion` iguales no son iguales para `equals`: se compara de qué tipo es. */
    private fun assertAddsReviews(fields: Map<String, Any?>) =
        assertEquals(FieldValue.arrayUnion("otro").javaClass, fields.getValue("reviews")?.javaClass)
}
