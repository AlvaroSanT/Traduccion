package com.translateme.alvaro.data.vocabulary

import com.translateme.alvaro.data.local.WordDao
import com.translateme.alvaro.domain.common.IdGenerator
import com.translateme.alvaro.domain.srs.QueueCandidate
import com.translateme.alvaro.domain.srs.Rating
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import com.translateme.alvaro.domain.vocabulary.Word
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import javax.inject.Inject

internal class RoomVocabularyRepository
    @Inject
    constructor(
        private val wordDao: WordDao,
        private val idGenerator: IdGenerator,
    ) : VocabularyRepository {
        override fun observeWords(
            userId: String,
            languageCode: String,
        ): Flow<List<Word>> = wordDao.observeAll(userId, languageCode).map { words -> words.map { it.toDomain() } }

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
        ) = wordDao.insert(word.toNewEntity(userId, pendingRevision = idGenerator.newId()))
    }
