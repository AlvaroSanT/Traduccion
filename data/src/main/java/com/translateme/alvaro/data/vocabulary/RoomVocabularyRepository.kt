package com.translateme.alvaro.data.vocabulary

import com.translateme.alvaro.data.local.AppDatabase
import com.translateme.alvaro.data.local.ReviewLogDao
import com.translateme.alvaro.data.local.WordDao
import com.translateme.alvaro.domain.common.IdGenerator
import com.translateme.alvaro.domain.srs.ReviewLog
import com.translateme.alvaro.domain.srs.SrsState
import com.translateme.alvaro.domain.vocabulary.VocabularyRepository
import com.translateme.alvaro.domain.vocabulary.Word
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

internal class RoomVocabularyRepository
    @Inject
    constructor(
        private val database: AppDatabase,
        private val wordDao: WordDao,
        private val reviewLogDao: ReviewLogDao,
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

        override suspend fun addWord(
            userId: String,
            word: Word,
        ) = wordDao.insert(word.toNewEntity(userId, pendingRevision = idGenerator.newId()))

        override suspend fun addReviews(
            userId: String,
            reviews: List<ReviewLog>,
            srsAfter: (Word, List<ReviewLog>) -> SrsState,
        ) = Unit
    }
