package com.translateme.alvaro.data.sync

import com.translateme.alvaro.data.local.StudyLanguageEntity
import com.translateme.alvaro.data.vocabulary.toDomain
import com.translateme.alvaro.domain.srs.FsrsScheduler
import com.translateme.alvaro.domain.srs.Rating
import com.translateme.alvaro.domain.srs.SrsState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant
import kotlin.time.Duration.Companion.seconds

/**
 * Cambios que chocan al subirlos: la tablet no ha recibido lo del móvil y Firestore rechaza lo que envía.
 * En tiempo real, porque Room usa sus propios hilos.
 */
@RunWith(RobolectricTestRunner::class)
class ConflictsTest {
    private val remote = FakeRemoteStore()
    private val phone = Device("movil", remote)
    private val tablet = Device("tablet", remote)

    @After
    fun tearDown() {
        phone.database.close()
        tablet.database.close()
    }

    @Test
    fun `M7 si la ultima edicion es la de quien sube despues, queda en los dos`() =
        sharedWord {
            phone.vocabulary.updateWord("ana", word("1", term = "Haus", updatedAt = 5))
            tablet.vocabulary.updateWord("ana", word("1", term = "Baum", updatedAt = 9))

            phone.upload()
            tablet.upload()

            whileListening(phone) { phone.awaitTerms("Baum") }
            assertInSync("1")
        }

    @Test
    fun `M7 si la ultima edicion es la de quien sube antes, queda en los dos`() =
        sharedWord {
            phone.vocabulary.updateWord("ana", word("1", term = "Haus", updatedAt = 9))
            tablet.vocabulary.updateWord("ana", word("1", term = "Baum", updatedAt = 5))

            phone.upload()
            tablet.upload()

            assertEquals("Haus", tablet.stored("1")?.term)
            assertInSync("1")
        }

    @Test
    fun `M8 editar una palabra que otro ha borrado la deja borrada en los dos`() =
        sharedWord {
            phone.delete("1")
            tablet.vocabulary.updateWord("ana", word("1", term = "Baum", updatedAt = 99))

            phone.upload()
            tablet.upload()

            assertNotNull(tablet.stored("1")?.deletedAt)
            assertInSync("1")
        }

    @Test
    fun `M8 borrar una palabra que otro ha editado la deja borrada en los dos`() =
        sharedWord {
            phone.vocabulary.updateWord("ana", word("1", term = "Haus", updatedAt = 99))
            tablet.delete("1")

            phone.upload()
            tablet.upload()

            whileListening(phone) { phone.awaitTerms() }
            assertNotNull(phone.stored("1")?.deletedAt)
            assertInSync("1")
        }

    @Test
    fun `M12c si los dos repasan la misma palabra quedan los dos repasos`() =
        sharedWord {
            phone.review("r1", "1", at = DAY)
            tablet.review("r2", "1", at = 3 * DAY)

            phone.upload()
            tablet.upload()

            whileListening(phone) { phone.await { phone.reviews("1").size == 2 } }
            assertEquals(listOf("r1", "r2"), tablet.reviews("1").map { it.id })
            assertEquals(2, tablet.stored("1")?.reps)
            assertInSync("1")
        }

    @Test
    fun `S11 y M9 los repasos de las 9 y las 11 cuentan en ese orden si se sube antes el de las 9`() =
        sharedWord {
            phone.review("r2", "1", at = NINE, Rating.AGAIN)
            tablet.review("r1", "1", at = ELEVEN, Rating.GOOD)

            phone.upload()
            tablet.upload()
            whileListening(phone) { phone.await { phone.reviews("1").size == 2 } }

            assertFailedAtNineAndPassedAtEleven()
        }

    @Test
    fun `S11 y M9 los repasos de las 9 y las 11 cuentan en ese orden si se sube antes el de las 11`() =
        sharedWord {
            phone.review("r2", "1", at = NINE, Rating.AGAIN)
            tablet.review("r1", "1", at = ELEVEN, Rating.GOOD)

            tablet.upload()
            phone.upload()
            whileListening(tablet) { tablet.await { tablet.reviews("1").size == 2 } }

            assertFailedAtNineAndPassedAtEleven()
        }

    @Test
    fun `S6 un repaso que se sube horas despues conserva en los dos la hora de la respuesta`() =
        sharedWord {
            tablet.review("r1", "1", at = TEN)
            remote.beforeAnswer = { throw RemoteUnavailableException() }
            assertEquals(UploadResult.RETRY, tablet.uploader.upload("ana"))
            remote.beforeAnswer = {}

            tablet.upload()
            whileListening(phone) { phone.await { phone.reviews("1").size == 1 } }

            assertEquals(listOf(TEN), tablet.reviews("1").map { it.reviewedAt })
            assertEquals(listOf(TEN), phone.reviews("1").map { it.reviewedAt })
            assertEquals(TEN, phone.stored("1")?.lastReviewAt)
            assertInSync("1")
        }

    @Test
    fun `M6 enviar dos veces el mismo repaso deja uno solo`() =
        sharedWord {
            tablet.review("r1", "1", at = TEN)
            remote.wordRequests.clear()
            tablet.uploadWithoutConfirmation()

            tablet.upload()
            whileListening(phone) { phone.await { phone.reviews("1").isNotEmpty() } }

            assertEquals(listOf(listOf("r1"), listOf("r1")), remote.wordRequests.map { lot -> lot.single().reviews.map { it.id } })
            assertEquals(listOf("r1"), remote.getWord("ana", "1")?.reviews?.map { it.id })
            assertEquals(1, phone.stored("1")?.reps)
            assertInSync("1")
        }

    @Test
    fun `si uno la edita y otro la repasa se conservan las dos cosas`() =
        sharedWord {
            phone.vocabulary.updateWord("ana", word("1", term = "Haus", updatedAt = 5))
            tablet.review("r1", "1", at = DAY)

            phone.upload()
            tablet.upload()

            whileListening(phone) { phone.await { phone.reviews("1").size == 1 } }
            assertEquals("Haus", tablet.stored("1")?.term)
            assertInSync("1")
        }

    @Test
    fun `M12d si se pierde la confirmacion de una subida y se vuelve a editar, la edicion se sube`() =
        sharedWord {
            tablet.vocabulary.updateWord("ana", word("1", term = "Haus", updatedAt = 5))
            tablet.review("r1", "1", at = DAY)
            tablet.uploadWithoutConfirmation()
            tablet.vocabulary.updateWord("ana", word("1", term = "Baum", updatedAt = 9))
            tablet.review("r2", "1", at = 3 * DAY)

            tablet.upload()

            whileListening(phone) { phone.awaitTerms("Baum") }
            assertEquals(listOf("r1", "r2"), phone.reviews("1").map { it.id })
            assertInSync("1")
        }

    @Test
    fun `M12d si se pierde la confirmacion de una palabra nueva y se borra, el borrado se sube`() =
        sharedWord {
            tablet.addWord("2")
            tablet.uploadWithoutConfirmation()
            whileListening(phone) { phone.awaitTerms("Umweg", "Umweg") }
            tablet.delete("2")

            tablet.upload()

            whileListening(phone) { phone.awaitTerms("Umweg") }
            assertInSync("2")
        }

    @Test
    fun `tras combinar un lote rechazado se vuelve a enviar entero`() =
        sharedWord {
            phone.vocabulary.updateWord("ana", word("1", term = "Haus", updatedAt = 5))
            phone.addWord("2", term = "Hund")
            phone.upload()
            tablet.vocabulary.updateWord("ana", word("1", term = "Baum", updatedAt = 9))
            tablet.addWord("3", term = "Katze")
            remote.wordRequests.clear()

            tablet.upload()

            assertEquals(listOf(setOf("1", "3"), setOf("1", "3")), remote.wordRequests.map { lot -> lot.map { it.word.id }.toSet() })
            // Lo que se baja para combinar trae también lo demás, y no se vuelve a pedir.
            tablet.awaitTerms("Baum", "Hund", "Katze")
            remote.deliveredWords.clear()
            whileListening(tablet) { tablet.await { "tablet-1" in remote.deliveredWords } }
            assertEquals(emptyList<String>(), remote.deliveredWords.getValue("tablet-1"))
        }

    @Test
    fun `si al combinar cambia un idioma, tambien se sube`() =
        sharedWord {
            phone.vocabulary.updateWord("ana", word("1", term = "Haus", updatedAt = 5))
            phone.upload()
            remote.saveLanguage("movil-1", RemoteLanguage("de", addedAt = 5, updatedAt = 9))
            tablet.review("r1", "1", at = DAY)

            tablet.upload()

            val language = StudyLanguageEntity("ana", "de", addedAt = 1, updatedAt = 9, isDirty = false, isDownloaded = true)
            assertEquals(language, tablet.database.studyLanguageDao().get("ana", "de"))
            assertEquals(listOf(1L to 9L), remote.languages.map { it.addedAt to it.updatedAt })
        }

    @Test
    fun `si no se puede leer lo del otro por falta de cupo, se reintenta mas tarde`() =
        sharedWord {
            phone.vocabulary.updateWord("ana", word("1", term = "Haus", updatedAt = 5))
            phone.upload()
            tablet.vocabulary.updateWord("ana", word("1", term = "Baum", updatedAt = 9))
            remote.beforeReading = { throw RemoteUnavailableException() }

            assertEquals(UploadResult.RETRY, tablet.uploader.upload("ana"))
            assertNotNull(tablet.stored("1")?.pendingRevision)

            remote.beforeReading = {}
            tablet.upload()
            whileListening(phone) { phone.awaitTerms("Baum") }
            assertInSync("1")
        }

    @Test
    fun `si Firestore no deja leer se informa, y las demas palabras se suben`() =
        sharedWord {
            phone.vocabulary.updateWord("ana", word("1", term = "Haus", updatedAt = 5))
            phone.upload()
            tablet.vocabulary.updateWord("ana", word("1", term = "Baum", updatedAt = 9))
            tablet.addWord("2")
            remote.beforeReading = { throw RequestRejectedException() }

            tablet.upload()

            assertNotNull(tablet.stored("1")?.pendingRevision)
            assertNull(tablet.stored("2")?.pendingRevision)
            assertTrue(tablet.reporter.reported.isNotEmpty())
        }

    /** La misma palabra en los dos, ya sincronizada. */
    private fun sharedWord(test: suspend CoroutineScope.() -> Unit) =
        runBlocking {
            phone.signIn()
            tablet.signIn()
            withTimeout(30.seconds) {
                phone.addWord("1")
                phone.upload()
                whileListening(tablet) { tablet.awaitTerms("Umweg") }
                test()
            }
        }

    /** Al revés acabaría en RELEARNING. Los `id` van al contrario que las horas, para que no decidan ellos. */
    private suspend fun assertFailedAtNineAndPassedAtEleven() {
        val scheduler = FsrsScheduler()
        val afterNine = scheduler.review(SrsState.new(Instant.ofEpochMilli(1)), Rating.AGAIN, Instant.ofEpochMilli(NINE))
        val expected = scheduler.review(afterNine, Rating.GOOD, Instant.ofEpochMilli(ELEVEN))
        assertEquals(expected, phone.stored("1")?.toDomain()?.srs)
        assertEquals(expected, tablet.stored("1")?.toDomain()?.srs)
        assertEquals(listOf("r2", "r1"), phone.reviews("1").map { it.id })
        assertEquals(phone.reviews("1"), tablet.reviews("1"))
        assertInSync("1")
    }

    /** Firestore lo guarda, pero la respuesta no llega. */
    private suspend fun Device.uploadWithoutConfirmation() {
        remote.afterSaving = { throw RemoteUnavailableException() }
        assertEquals(UploadResult.RETRY, uploader.upload("ana"))
        remote.afterSaving = {}
    }

    /** Los dos tienen lo mismo que Firestore, sin nada pendiente ni ningún error. */
    private suspend fun assertInSync(id: String) {
        val stored = phone.stored(id)
        assertEquals(stored, tablet.stored(id))
        assertEquals(remote.revisions[id], stored?.remoteRevision)
        assertNull(stored?.pendingRevision)
        assertEquals(emptyList<Throwable>(), phone.reporter.reported + tablet.reporter.reported)
    }

    private companion object {
        const val DAY = 24 * 60 * 60 * 1_000L
        const val HOUR = DAY / 24
        const val NINE = DAY + 9 * HOUR
        const val TEN = DAY + 10 * HOUR
        const val ELEVEN = DAY + 11 * HOUR
    }
}
