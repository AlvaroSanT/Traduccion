package com.translateme.alvaro.data.vocabulary

import androidx.room3.withWriteTransaction
import com.translateme.alvaro.data.local.AppDatabase
import com.translateme.alvaro.data.local.ReviewLogDao
import com.translateme.alvaro.data.local.WordDao
import com.translateme.alvaro.data.local.WordEntity
import com.translateme.alvaro.domain.common.IdGenerator
import com.translateme.alvaro.domain.srs.QueueCandidate
import com.translateme.alvaro.domain.srs.Rating
import com.translateme.alvaro.domain.srs.ReviewLog
import com.translateme.alvaro.domain.srs.SrsState
import com.translateme.alvaro.domain.sync.UploadScheduler
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import com.translateme.alvaro.domain.vocabulary.Word
import com.translateme.alvaro.domain.vocabulary.WordMatches
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import javax.inject.Inject

internal class RoomVocabularyRepository
    @Inject
    constructor(
        private val database: AppDatabase,
        private val wordDao: WordDao,
        private val reviewLogDao: ReviewLogDao,
        private val uploads: UploadScheduler,
        private val idGenerator: IdGenerator,
    ) : VocabularyRepository {
        override fun observeWords(
            userId: String,
            languageCode: String,
        ): Flow<List<Word>> = wordDao.observeAll(userId, languageCode).map { words -> words.map { it.toDomain() } }

        override fun searchWords(
            userId: String,
            languageCode: String,
            term: String,
            translation: String,
        ): Flow<WordMatches> =
            wordDao.observeAllWithMatch(userId, languageCode, containsPattern(term), containsPattern(translation)).map { words ->
                WordMatches(words.filter { it.isMatch }.map { it.word.toDomain() }, totalCount = words.size)
            }

        override suspend fun getWord(
            userId: String,
            id: String,
        ): Word? = wordDao.get(userId, id)?.toDomain()

        override suspend fun getQueueCandidates(
            userId: String,
            languageCode: String,
        ): List<QueueCandidate> =
            wordDao.getAllWithLastRating(userId, languageCode, Rating.GOOD).map {
                QueueCandidate(it.word.toDomain(), lastCorrectAt = it.lastRatedAt?.let(Instant::ofEpochMilli))
            }

        override suspend fun addWord(
            userId: String,
            word: Word,
        ) {
            wordDao.insert(word.toNewEntity(userId, pendingRevision = idGenerator.newId()))
            uploads.schedule(userId)
        }

        override suspend fun updateWord(
            userId: String,
            word: Word,
        ): Boolean {
            val isSaved =
                database.withWriteTransaction {
                    val saved = wordDao.get(userId, word.id)
                    if (saved != null) {
                        wordDao.update(saved.withContent(word).copy(isContentDirty = true, pendingRevision = idGenerator.newId()))
                    }
                    saved != null
                }
            if (isSaved) uploads.schedule(userId)
            return isSaved
        }

        override suspend fun addReviews(
            userId: String,
            reviews: List<ReviewLog>,
            srsAfter: (Word, List<ReviewLog>) -> SrsState,
        ) {
            database.withWriteTransaction {
                for ((wordId, wordReviews) in reviews.groupBy { it.wordId }) {
                    val word = wordDao.get(userId, wordId) ?: continue
                    val rowIds = reviewLogDao.insertMissing(wordReviews.map { it.toNewEntity() })
                    if (rowIds.all { it == NOT_INSERTED }) continue
                    val srs = srsAfter(word.toDomain(), reviewLogDao.getForWord(userId, wordId).map { it.toDomain() })
                    wordDao.update(word.withSrs(srs).copy(pendingRevision = idGenerator.newId()))
                }
            }
            uploads.schedule(userId)
        }

        override suspend fun markForDeletion(
            userId: String,
            id: String,
            now: Instant,
        ) = wordDao.markForDeletion(userId, id, now.toEpochMilli())

        override fun observePendingDeletionCount(userId: String): Flow<Int> = wordDao.observePendingDeletionCount(userId)

        override suspend fun undoDeletions(userId: String) {
            wordDao.undoDeletions(userId)
            // Mientras se podía deshacer, sus cambios sin subir han esperado.
            uploads.schedule(userId)
        }

        override suspend fun confirmDeletions(
            userId: String,
            now: Instant,
        ) {
            database.withWriteTransaction {
                // Lo de un invitado nunca se sube: no hay a quién contarle que se ha borrado.
                wordDao.deletePendingOfGuest(userId)
                reviewLogDao.deleteOfPendingDeletions(userId)
                replaceWithTombstones(wordDao.getPendingDeletions(userId), now)
            }
            uploads.schedule(userId)
        }

        override suspend fun deleteVocabulary(
            userId: String,
            languageCode: String,
            now: Instant,
        ) {
            database.withWriteTransaction {
                // Como en `confirmDeletions`: de un invitado no queda nada que subir.
                wordDao.deleteLanguageOfGuest(userId, languageCode)
                reviewLogDao.deleteOfLanguage(userId, languageCode)
                replaceWithTombstones(wordDao.getAllWithPendingDeletions(userId, languageCode), now)
            }
            uploads.schedule(userId)
        }

        private suspend fun replaceWithTombstones(
            words: List<WordEntity>,
            now: Instant,
        ) = words.forEach {
            wordDao.update(it.toTombstone(deletedAt = now.toEpochMilli(), pendingRevision = idGenerator.newId()))
        }

        private companion object {
            /** Lo que devuelve Room por cada fila que ya existía. */
            const val NOT_INSERTED = -1L

            /** Lo que tiene un significado especial en `LIKE`, con su carácter de escape. */
            val likeSpecials = Regex("""[%_\\]""")

            /** El patrón de `LIKE` de los textos que contienen [text] tal cual. */
            fun containsPattern(text: String) = "%" + text.replace(likeSpecials) { "\\" + it.value } + "%"
        }
    }
