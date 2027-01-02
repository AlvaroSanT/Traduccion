package com.translateme.alvaro.domain.vocabulary

import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.domain.srs.FsrsState
import com.translateme.alvaro.domain.srs.QueueCandidate
import com.translateme.alvaro.domain.srs.Rating
import com.translateme.alvaro.domain.srs.ReviewLog
import com.translateme.alvaro.domain.srs.SrsState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.Locale

/** Los mismos casos para el fake y para la implementación real, para que el fake no mienta. */
abstract class VocabularyRepositoryContract {
    protected abstract val repository: VocabularyRepository

    /** Crea el usuario y su idioma de estudio, si la implementación los necesita. */
    protected abstract suspend fun givenStudyLanguage(
        userId: String,
        languageCode: String,
    )

    /** Todos los repasos guardados de una palabra. */
    protected abstract suspend fun savedReviews(
        userId: String,
        wordId: String,
    ): List<ReviewLog>

    @Test
    fun `M1 las palabras de un usuario nunca aparecen en las consultas de otro`() =
        runTest {
            givenStudyLanguage("ana", "de")
            givenStudyLanguage("luis", "de")
            val anaWord = word(id = "1", term = "Umweg")
            val luisWord = word(id = "2", term = "Haus")
            repository.addWord("ana", anaWord)
            repository.addWord("luis", luisWord)

            assertEquals(listOf(anaWord), repository.observeWords("ana", "de").first())
            assertEquals(listOf(luisWord), repository.observeWords("luis", "de").first())
            assertEquals(anaWord, repository.getWord("ana", "1"))
            assertNull(repository.getWord("luis", "1"))
        }

    @Test
    fun `solo aparecen las palabras del idioma pedido`() =
        runTest {
            givenStudyLanguage("ana", "de")
            givenStudyLanguage("ana", "fr")
            val german = word(id = "1", languageCode = "de")
            repository.addWord("ana", german)
            repository.addWord("ana", word(id = "2", languageCode = "fr"))

            assertEquals(listOf(german), repository.observeWords("ana", "de").first())
        }

    @Test
    fun `M2 buscar sin acentos encuentra las palabras que los llevan, por el termino o por la traduccion`() =
        runTest {
            givenStudyLanguage("ana", "de")
            repository.addWord("ana", word(id = "1", term = "Übung", translation = "práctica"))
            repository.addWord("ana", word(id = "2", term = "übü"))
            repository.addWord("ana", word(id = "3", term = "Haus"))

            assertEquals(listOf("1", "2"), found("ubu"))
            assertEquals(listOf("1"), found("pract"))
            assertEquals(listOf("2", "3"), found("rodeo"))
            assertEquals(emptyList<String>(), found("casa"))
        }

    @Test
    fun `M3 los caracteres especiales de la busqueda se buscan tal cual`() =
        runTest {
            givenStudyLanguage("ana", "de")
            listOf("100%", "a_b", "c\\d", "axb").forEach { repository.addWord("ana", word(id = it, term = it)) }
            repository.addWord("ana", word(id = "translation", translation = "50% más"))

            assertEquals(listOf("100%", "translation"), found("%"))
            assertEquals(listOf("a_b"), found("a_b"))
            assertEquals(listOf("c\\d"), found("\\"))
            assertEquals(emptyList<String>(), found("\\%"))
        }

    @Test
    fun `cada texto se busca solo en su campo`() =
        runTest {
            givenStudyLanguage("ana", "de")
            repository.addWord("ana", word(id = "1", term = "Haus", translation = "casa"))

            assertEquals(
                1,
                repository
                    .searchWords("ana", "de", term = "haus", translation = "haus")
                    .first()
                    .words.size,
            )
            assertEquals(
                0,
                repository
                    .searchWords("ana", "de", term = "casa", translation = "haus")
                    .first()
                    .words.size,
            )
        }

    @Test
    fun `M1 solo se buscan las palabras del usuario y del idioma, sin las pendientes de borrar, y se sabe cuantas hay`() =
        runTest {
            givenStudyLanguage("ana", "de")
            givenStudyLanguage("ana", "fr")
            givenStudyLanguage("luis", "de")
            val expected = word(id = "1")
            repository.addWord("ana", expected)
            repository.addWord("ana", word(id = "2", term = "Haus", translation = "casa"))
            repository.addWord("ana", word(id = "3", languageCode = "fr"))
            repository.addWord("luis", word(id = "4"))
            repository.addWord("ana", word(id = "5"))
            repository.markForDeletion("ana", "5", DELETED_AT)

            assertEquals(WordMatches(listOf(expected), totalCount = 2), repository.searchWords("ana", "de", "umweg", "umweg").first())
        }

    private suspend fun found(text: String) =
        repository
            .searchWords("ana", "de", term = text, translation = text)
            .first()
            .words
            .map { it.id }
            .sorted()

    @Test
    fun `una palabra que se guarda mientras se observa la lista aparece en ella`() =
        runTest {
            givenStudyLanguage("ana", "de")
            val first = word(id = "1")
            val second = word(id = "2")
            repository.addWord("ana", first)
            val seen = mutableListOf<Set<Word>>()

            repository.observeWords("ana", "de").takeWhile { it.size < 2 || !seen.add(it.toSet()) }.collect { words ->
                seen += words.toSet()
                repository.addWord("ana", second)
            }

            assertEquals(listOf(setOf(first), setOf(first, second)), seen)
        }

    @Test
    fun `una palabra guardada se lee con todos sus datos y como Nueva`() =
        runTest {
            givenStudyLanguage("ana", "de")
            val now = Instant.parse("2026-01-02T10:00:00.123456Z")
            repository.addWord(
                "ana",
                newWord("1", "de", " Übung ", " Práctica ", PartOfSpeech.NOUN, Locale.forLanguageTag("es"), now),
            )

            val saved = checkNotNull(repository.getWord("ana", "1"))

            val savedAt = Instant.parse("2026-01-02T10:00:00.123Z")
            assertEquals("de", saved.languageCode)
            assertEquals("Übung", saved.term)
            assertEquals("übung", saved.normalizedTerm)
            assertEquals("ubung", saved.searchTerm)
            assertEquals("Práctica", saved.translation)
            assertEquals("practica", saved.normalizedTranslation)
            assertEquals(PartOfSpeech.NOUN, saved.partOfSpeech)
            assertEquals(savedAt, saved.createdAt)
            assertEquals(savedAt, saved.updatedAt)
            assertEquals(FsrsState.NEW, saved.srs.fsrsState)
            assertEquals(savedAt, saved.srs.due)
            assertEquals(0, saved.srs.reps)
            assertEquals(0, saved.srs.lapses)
            assertNull(saved.srs.lastReviewAt)
        }

    @Test
    fun `el tipo de palabra es opcional`() =
        runTest {
            givenStudyLanguage("ana", "de")
            repository.addWord("ana", word(id = "1", partOfSpeech = null))

            assertNull(checkNotNull(repository.getWord("ana", "1")).partOfSpeech)
        }

    @Test
    fun `guardar dos veces el mismo id falla y no cambia la palabra`() =
        runTest {
            givenStudyLanguage("ana", "de")
            val original = word(id = "1", term = "Umweg")
            repository.addWord("ana", original)

            val failure = runCatching { repository.addWord("ana", word(id = "1", term = "Haus")) }

            assertThrows(Exception::class.java) { failure.getOrThrow() }
            assertEquals(original, repository.getWord("ana", "1"))
        }

    @Test
    fun `S9 editar cambia los textos, el tipo y la fecha de cambio, y nada más`() =
        runTest {
            givenStudyLanguage("ana", "de")
            val other = word(id = "2")
            repository.addWord("ana", word(id = "1"))
            repository.addWord("ana", other)
            repository.addReviews("ana", listOf(review("r1", wordId = "1"))) { _, _ -> SRS_AFTER }
            val edited =
                word(id = "1", term = "Übung", partOfSpeech = null)
                    .copy(translation = "Práctica", normalizedTranslation = "practica", updatedAt = Instant.parse("2026-01-04T10:00:00Z"))

            // Lleva el estado SRS de antes del repaso, como si se hubiera guardado mientras se editaba.
            assertTrue(repository.updateWord("ana", edited))

            assertEquals(edited.copy(srs = SRS_AFTER), repository.getWord("ana", "1"))
            assertEquals(listOf(review("r1", wordId = "1")), savedReviews("ana", "1"))
            assertEquals(other, repository.getWord("ana", "2"))
        }

    @Test
    fun `editar una palabra que no existe o es de otro no guarda nada`() =
        runTest {
            givenStudyLanguage("ana", "de")
            givenStudyLanguage("luis", "de")
            repository.addWord("luis", word(id = "2"))

            assertFalse(repository.updateWord("ana", word(id = "1", term = "Haus")))
            assertFalse(repository.updateWord("ana", word(id = "2", term = "Haus")))

            assertEquals(emptyList<Word>(), repository.observeWords("ana", "de").first())
            assertEquals(word(id = "2"), repository.getWord("luis", "2"))
        }

    @Test
    fun `guardar repasos cambia el estado SRS de sus palabras y nada más`() =
        runTest {
            givenStudyLanguage("ana", "de")
            val reviewed = word(id = "1")
            val other = word(id = "2")
            repository.addWord("ana", reviewed)
            repository.addWord("ana", other)

            repository.addReviews("ana", listOf(review("r1", wordId = "1"))) { _, _ -> SRS_AFTER }

            assertEquals(listOf(review("r1", wordId = "1")), savedReviews("ana", "1"))
            assertEquals(reviewed.copy(srs = SRS_AFTER), repository.getWord("ana", "1"))
            assertEquals(emptyList<ReviewLog>(), savedReviews("ana", "2"))
            assertEquals(other, repository.getWord("ana", "2"))
        }

    @Test
    fun `el estado SRS se calcula con la palabra y todos sus repasos`() =
        runTest {
            givenStudyLanguage("ana", "de")
            repository.addWord("ana", word(id = "1"))
            repository.addWord("ana", word(id = "2"))
            repository.addReviews("ana", listOf(review("r1", "1"), review("r2", "2"))) { _, _ -> SRS_AFTER }
            val received = mutableListOf<Pair<Word, Set<ReviewLog>>>()

            repository.addReviews("ana", listOf(review("r3", "1", Rating.AGAIN))) { word, reviews ->
                received += word to reviews.toSet()
                SRS_AFTER
            }

            val expected = word(id = "1").copy(srs = SRS_AFTER) to setOf(review("r1", "1"), review("r3", "1", Rating.AGAIN))
            assertEquals(listOf(expected), received)
        }

    @Test
    fun `D2 un repaso que ya existe no se guarda otra vez ni recalcula la palabra`() =
        runTest {
            givenStudyLanguage("ana", "de")
            repository.addWord("ana", word(id = "1"))
            repository.addReviews("ana", listOf(review("r1", "1"))) { _, _ -> SRS_AFTER }

            repository.addReviews("ana", listOf(review("r1", "1", Rating.AGAIN))) { _, _ -> error("No hay nada que recalcular") }

            assertEquals(listOf(review("r1", "1")), savedReviews("ana", "1"))
            assertEquals(SRS_AFTER, repository.getWord("ana", "1")?.srs)
        }

    @Test
    fun `D3 los repasos de palabras que no existen o son de otro se omiten y el resto se guarda`() =
        runTest {
            givenStudyLanguage("ana", "de")
            givenStudyLanguage("luis", "de")
            repository.addWord("ana", word(id = "1"))
            repository.addWord("luis", word(id = "2"))

            repository.addReviews(
                "ana",
                listOf(review("r1", "no existe"), review("r2", "2"), review("r3", "1")),
            ) { _, _ -> SRS_AFTER }

            assertEquals(listOf(review("r3", "1")), savedReviews("ana", "1"))
            assertEquals(SRS_AFTER, repository.getWord("ana", "1")?.srs)
            assertEquals(emptyList<ReviewLog>(), savedReviews("luis", "2"))
            assertEquals(word(id = "2"), repository.getWord("luis", "2"))
        }

    @Test
    fun `S5b si falla a la mitad no se guarda ningún repaso ni cambia ninguna palabra`() =
        runTest {
            givenStudyLanguage("ana", "de")
            repository.addWord("ana", word(id = "1"))
            repository.addWord("ana", word(id = "2"))
            var calls = 0

            val failure =
                runCatching {
                    repository.addReviews("ana", listOf(review("r1", "1"), review("r2", "2"))) { _, _ ->
                        if (++calls == 2) error("fallo en la segunda palabra")
                        SRS_AFTER
                    }
                }

            assertEquals("fallo en la segunda palabra", failure.exceptionOrNull()?.message)
            for (id in listOf("1", "2")) {
                assertEquals(emptyList<ReviewLog>(), savedReviews("ana", id))
                assertEquals(word(id = id), repository.getWord("ana", id))
            }
        }

    @Test
    fun `S3 cada palabra es candidata una sola vez, con su último acierto`() =
        runTest {
            givenStudyLanguage("ana", "de")
            val words = listOf("acertada", "fallada", "sin repasos").map { word(id = it) }
            words.forEach { repository.addWord("ana", it) }
            val firstReview = Instant.parse("2026-01-03T10:00:00Z")
            val lastCorrect = firstReview.plusSeconds(60)
            givenReview("acertada", Rating.GOOD, lastCorrect)
            givenReview("acertada", Rating.GOOD, firstReview)
            givenReview("acertada", Rating.AGAIN, lastCorrect.plusSeconds(60))
            givenReview("fallada", Rating.AGAIN, firstReview)

            assertEquals(
                listOf(
                    QueueCandidate(words[0], lastCorrectAt = lastCorrect),
                    QueueCandidate(words[1], lastCorrectAt = null),
                    QueueCandidate(words[2], lastCorrectAt = null),
                ),
                repository.getQueueCandidates("ana", "de").sortedBy { it.word.id },
            )
        }

    @Test
    fun `M1 solo son candidatas las palabras del usuario y del idioma pedidos`() =
        runTest {
            givenStudyLanguage("ana", "de")
            givenStudyLanguage("ana", "fr")
            givenStudyLanguage("luis", "de")
            val expected = word(id = "1", languageCode = "de")
            repository.addWord("ana", expected)
            repository.addWord("ana", word(id = "2", languageCode = "fr"))
            repository.addWord("luis", word(id = "3", languageCode = "de"))

            assertEquals(listOf(QueueCandidate(expected, null)), repository.getQueueCandidates("ana", "de"))
        }

    @Test
    fun `una palabra con el borrado pendiente no aparece en ningún sitio ni se puede cambiar`() =
        runTest {
            givenStudyLanguage("ana", "de")
            val other = word(id = "2")
            repository.addWord("ana", word(id = "1"))
            repository.addWord("ana", other)

            repository.markForDeletion("ana", "1", DELETED_AT)

            assertEquals(listOf(other), repository.observeWords("ana", "de").first())
            assertNull(repository.getWord("ana", "1"))
            assertEquals(listOf(other), repository.getQueueCandidates("ana", "de").map { it.word })
            assertFalse(repository.updateWord("ana", word(id = "1", term = "Haus")))
            assertEquals(1, repository.observePendingDeletionCount("ana").first())
        }

    @Test
    fun `M10 S10b al deshacer vuelven todas las palabras, con su estado SRS y su historial`() =
        runTest {
            givenStudyLanguage("ana", "de")
            listOf("1", "2").forEach { repository.addWord("ana", word(id = it)) }
            repository.addReviews("ana", listOf(review("r1", "1"), review("r2", "2"))) { _, _ -> SRS_AFTER }
            val before = repository.observeWords("ana", "de").first().toSet()
            listOf("1", "2").forEach { repository.markForDeletion("ana", it, DELETED_AT) }
            assertEquals(2, repository.observePendingDeletionCount("ana").first())

            repository.undoDeletions("ana")

            assertEquals(before, repository.observeWords("ana", "de").first().toSet())
            assertEquals(listOf(review("r1", "1")), savedReviews("ana", "1"))
            assertEquals(listOf(review("r2", "2")), savedReviews("ana", "2"))
            assertEquals(0, repository.observePendingDeletionCount("ana").first())
        }

    @Test
    fun `un borrado definitivo ya no se deshace, y no toca las demás palabras`() =
        runTest {
            givenStudyLanguage("ana", "de")
            val other = word(id = "2").copy(srs = SRS_AFTER)
            repository.addWord("ana", word(id = "1"))
            repository.addWord("ana", word(id = "2"))
            repository.addReviews("ana", listOf(review("r1", "1"), review("r2", "2"))) { _, _ -> SRS_AFTER }
            repository.markForDeletion("ana", "1", DELETED_AT)

            repository.confirmDeletions("ana", DELETED_AT)
            assertEquals(0, repository.observePendingDeletionCount("ana").first())
            repository.undoDeletions("ana")

            assertEquals(listOf(other), repository.observeWords("ana", "de").first())
            assertEquals(emptyList<ReviewLog>(), savedReviews("ana", "1"))
            assertEquals(listOf(review("r2", "2")), savedReviews("ana", "2"))
        }

    @Test
    fun `M1 borrar, deshacer y confirmar no tocan las palabras de otro usuario`() =
        runTest {
            givenStudyLanguage("ana", "de")
            givenStudyLanguage("luis", "de")
            val luisWord = word(id = "2")
            repository.addWord("luis", luisWord)

            repository.markForDeletion("ana", "2", DELETED_AT)
            assertEquals(luisWord, repository.getWord("luis", "2"))

            repository.markForDeletion("luis", "2", DELETED_AT)
            assertEquals(0, repository.observePendingDeletionCount("ana").first())
            repository.undoDeletions("ana")
            assertEquals(1, repository.observePendingDeletionCount("luis").first())
            repository.confirmDeletions("ana", DELETED_AT)
            repository.undoDeletions("luis")
            assertEquals(luisWord, repository.getWord("luis", "2"))
        }

    @Test
    fun `borrar un vocabulario quita sus palabras y repasos, también las pendientes, y no toca los demás idiomas`() =
        runTest {
            givenStudyLanguage("ana", "de")
            givenStudyLanguage("ana", "fr")
            listOf("1", "2").forEach { repository.addWord("ana", word(id = it)) }
            repository.addWord("ana", word(id = "3", languageCode = "fr"))
            repository.addWord("ana", word(id = "4", languageCode = "fr"))
            repository.addReviews("ana", listOf(review("r1", "1"), review("r2", "2"), review("r3", "3"))) { _, _ -> SRS_AFTER }
            repository.markForDeletion("ana", "2", DELETED_AT)
            repository.markForDeletion("ana", "4", DELETED_AT)

            repository.deleteVocabulary("ana", "de", DELETED_AT)
            assertEquals(1, repository.observePendingDeletionCount("ana").first())
            repository.undoDeletions("ana")

            assertEquals(emptyList<Word>(), repository.observeWords("ana", "de").first())
            listOf("1", "2").forEach { assertEquals(emptyList<ReviewLog>(), savedReviews("ana", it)) }
            val french = listOf(word(id = "3", languageCode = "fr").copy(srs = SRS_AFTER), word(id = "4", languageCode = "fr"))
            assertEquals(french, repository.observeWords("ana", "fr").first().sortedBy { it.id })
            assertEquals(listOf(review("r3", "3")), savedReviews("ana", "3"))
        }

    @Test
    fun `M1 borrar un vocabulario no toca el de otro usuario`() =
        runTest {
            givenStudyLanguage("ana", "de")
            givenStudyLanguage("luis", "de")
            repository.addWord("ana", word(id = "1"))
            repository.addWord("luis", word(id = "2"))

            repository.deleteVocabulary("ana", "de", DELETED_AT)

            assertNull(repository.getWord("ana", "1"))
            assertEquals(word(id = "2"), repository.getWord("luis", "2"))
        }

    /** Guarda un repaso de una palabra de Ana que ya existe, sin cambiar su estado SRS. */
    private suspend fun givenReview(
        wordId: String,
        rating: Rating,
        at: Instant,
    ) = repository.addReviews(
        "ana",
        listOf(ReviewLog("$wordId-$at", wordId, rating, at, GameMode.SURVIVAL)),
    ) { word, _ -> word.srs }

    private fun review(
        id: String,
        wordId: String,
        rating: Rating = Rating.GOOD,
    ) = ReviewLog(id, wordId, rating, Instant.parse("2026-01-03T10:00:00.123Z"), GameMode.TIME_ATTACK)

    protected fun word(
        id: String,
        languageCode: String = "de",
        term: String = "Umweg",
        partOfSpeech: PartOfSpeech? = PartOfSpeech.NOUN,
        translation: String = "rodeo",
    ): Word =
        newWord(
            id = id,
            languageCode = languageCode,
            term = term,
            translation = translation,
            partOfSpeech = partOfSpeech,
            translationLocale = Locale.forLanguageTag("es"),
            now = Instant.parse("2026-01-02T10:00:00Z"),
        )

    private companion object {
        val DELETED_AT: Instant = Instant.parse("2026-01-06T10:00:00Z")
        val SRS_AFTER =
            SrsState(
                due = Instant.parse("2026-01-05T10:00:00.123Z"),
                stability = 2.5,
                difficulty = 4.5,
                reps = 3,
                lapses = 1,
                fsrsState = FsrsState.RELEARNING,
                lastReviewAt = Instant.parse("2026-01-03T10:00:00.123Z"),
            )
    }
}
