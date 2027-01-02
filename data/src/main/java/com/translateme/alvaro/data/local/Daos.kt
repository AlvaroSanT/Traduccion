package com.translateme.alvaro.data.local

import androidx.room3.Dao
import androidx.room3.Embedded
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Update
import com.translateme.alvaro.domain.srs.Rating
import kotlinx.coroutines.flow.Flow

// Toda consulta filtra por usuario, o por palabras que ya se han filtrado. Las de palabras, además, ocultan las borradas,
// salvo las que tratan los borrados pendientes y las de sincronizar.

@Dao
internal interface UserDao {
    @Insert
    suspend fun insert(user: UserEntity)

    /** Si ya existe, no la toca. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(user: UserEntity)

    @Query("SELECT * FROM users WHERE id = :userId")
    fun observe(userId: String): Flow<UserEntity?>

    /** `null` si no existe. */
    @Query("SELECT isGuest FROM users WHERE id = :userId")
    suspend fun isGuest(userId: String): Boolean?

    /** Borra en cascada sus idiomas, palabras, repasos y estado de sincronización. */
    @Query("DELETE FROM users WHERE id = :userId")
    suspend fun delete(userId: String)
}

@Dao
internal interface StudyLanguageDao {
    @Insert
    suspend fun insert(language: StudyLanguageEntity)

    /** Si ya existe, no lo toca. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(language: StudyLanguageEntity)

    @Query("UPDATE study_languages SET updatedAt = :updatedAt, isDirty = 1 WHERE userId = :userId AND languageCode = :languageCode")
    suspend fun markSelected(
        userId: String,
        languageCode: String,
        updatedAt: Long,
    )

    @Query("SELECT * FROM study_languages WHERE userId = :userId AND languageCode = :languageCode")
    fun observe(
        userId: String,
        languageCode: String,
    ): Flow<StudyLanguageEntity?>

    @Update
    suspend fun update(language: StudyLanguageEntity)

    @Query("SELECT * FROM study_languages WHERE userId = :userId AND languageCode = :languageCode")
    suspend fun get(
        userId: String,
        languageCode: String,
    ): StudyLanguageEntity?

    @Query("SELECT * FROM study_languages WHERE userId = :userId")
    fun observeAll(userId: String): Flow<List<StudyLanguageEntity>>

    /** Los códigos de sus idiomas, primero el último que eligió. */
    @Query("SELECT languageCode FROM study_languages WHERE userId = :userId ORDER BY updatedAt DESC, languageCode")
    suspend fun getCodesByLastSelected(userId: String): List<String>

    @Query("SELECT COUNT(*) FROM study_languages WHERE userId = :userId AND isDownloaded = 1")
    suspend fun countDownloaded(userId: String): Int

    /** Los códigos de los idiomas cuyo vocabulario falta por bajar, primero el último que eligió. */
    @Query("SELECT languageCode FROM study_languages WHERE userId = :userId AND isDownloaded = 0 ORDER BY updatedAt DESC, languageCode")
    suspend fun getNotDownloaded(userId: String): List<String>

    @Query("UPDATE study_languages SET isDownloaded = 1 WHERE userId = :userId AND languageCode = :languageCode")
    suspend fun markDownloaded(
        userId: String,
        languageCode: String,
    )

    @Query("SELECT * FROM study_languages WHERE userId = :userId AND isDirty = 1")
    suspend fun getDirty(userId: String): List<StudyLanguageEntity>

    /** Se ha subido con [sentUpdatedAt]. Si ha cambiado entretanto, sigue marcado. */
    @Query(
        "UPDATE study_languages SET isDirty = 0 " +
            "WHERE userId = :userId AND languageCode = :languageCode AND updatedAt = :sentUpdatedAt",
    )
    suspend fun confirmUpload(
        userId: String,
        languageCode: String,
        sentUpdatedAt: Long,
    )

    /** Sus idiomas, también los que no tienen palabras. No cuenta las borradas ni las pendientes de borrar. */
    @Query(
        "SELECT study_languages.languageCode, COUNT(words.id) AS wordCount FROM study_languages " +
            "LEFT JOIN words ON words.userId = study_languages.userId AND words.languageCode = study_languages.languageCode " +
            "AND words.deletedAt IS NULL AND words.pendingDeletionAt IS NULL " +
            "WHERE study_languages.userId = :userId GROUP BY study_languages.languageCode",
    )
    fun observeWordCounts(userId: String): Flow<List<LanguageWordCount>>
}

internal data class LanguageWordCount(
    val languageCode: String,
    val wordCount: Int,
)

@Dao
internal interface WordDao {
    @Insert
    suspend fun insert(word: WordEntity)

    @Update
    suspend fun update(word: WordEntity)

    @Query(
        "SELECT * FROM words WHERE userId = :userId AND languageCode = :languageCode " +
            "AND deletedAt IS NULL AND pendingDeletionAt IS NULL",
    )
    fun observeAll(
        userId: String,
        languageCode: String,
    ): Flow<List<WordEntity>>

    /**
     * Las mismas que [observeAll], cada una con si coincide. Los dos patrones son de `LIKE`, con `\` como carácter de
     * escape. Vienen todas para que las que coinciden y el total sean siempre del mismo momento.
     */
    @Query(
        "SELECT *, (searchTerm LIKE :termPattern ESCAPE '\\' " +
            "OR normalizedTranslation LIKE :translationPattern ESCAPE '\\') AS isMatch " +
            "FROM words WHERE userId = :userId AND languageCode = :languageCode " +
            "AND deletedAt IS NULL AND pendingDeletionAt IS NULL",
    )
    fun observeAllWithMatch(
        userId: String,
        languageCode: String,
        termPattern: String,
        translationPattern: String,
    ): Flow<List<WordWithMatch>>

    @Query(
        "SELECT * FROM words WHERE userId = :userId AND id = :id " +
            "AND deletedAt IS NULL AND pendingDeletionAt IS NULL",
    )
    suspend fun get(
        userId: String,
        id: String,
    ): WordEntity?

    /** Como está guardada, también borrada o pendiente de borrar. Solo para sincronizar. */
    @Query("SELECT * FROM words WHERE userId = :userId AND id = :id")
    suspend fun getStored(
        userId: String,
        id: String,
    ): WordEntity?

    /** Las palabras de un idioma con la hora de su último repaso con [rating]. */
    @Query(
        "SELECT *, (SELECT MAX(reviewedAt) FROM review_logs WHERE wordId = words.id AND rating = :rating) AS lastRatedAt " +
            "FROM words WHERE userId = :userId AND languageCode = :languageCode " +
            "AND deletedAt IS NULL AND pendingDeletionAt IS NULL",
    )
    suspend fun getAllWithLastRating(
        userId: String,
        languageCode: String,
        rating: Rating,
    ): List<WordWithLastRating>

    @Query(
        "UPDATE words SET pendingDeletionAt = :now WHERE userId = :userId AND id = :id " +
            "AND deletedAt IS NULL AND pendingDeletionAt IS NULL",
    )
    suspend fun markForDeletion(
        userId: String,
        id: String,
        now: Long,
    )

    @Query("SELECT COUNT(*) FROM words WHERE userId = :userId AND deletedAt IS NULL AND pendingDeletionAt IS NOT NULL")
    fun observePendingDeletionCount(userId: String): Flow<Int>

    @Query("SELECT * FROM words WHERE userId = :userId AND deletedAt IS NULL AND pendingDeletionAt IS NOT NULL")
    suspend fun getPendingDeletions(userId: String): List<WordEntity>

    @Query("UPDATE words SET pendingDeletionAt = NULL WHERE userId = :userId AND deletedAt IS NULL")
    suspend fun undoDeletions(userId: String)

    /** Si el usuario es un invitado, elimina sus palabras pendientes de borrar, y en cascada sus repasos. Si no, nada. */
    @Query(
        "DELETE FROM words WHERE userId = :userId AND deletedAt IS NULL AND pendingDeletionAt IS NOT NULL " +
            "AND EXISTS (SELECT 1 FROM users WHERE id = :userId AND isGuest = 1)",
    )
    suspend fun deletePendingOfGuest(userId: String)

    /** Las palabras sin borrar de un idioma, también las pendientes de borrar. */
    @Query("SELECT * FROM words WHERE userId = :userId AND languageCode = :languageCode AND deletedAt IS NULL")
    suspend fun getAllWithPendingDeletions(
        userId: String,
        languageCode: String,
    ): List<WordEntity>

    /** Si el usuario es un invitado, elimina sus palabras de un idioma, y en cascada sus repasos. Si no, nada. */
    @Query(
        "DELETE FROM words WHERE userId = :userId AND languageCode = :languageCode " +
            "AND EXISTS (SELECT 1 FROM users WHERE id = :userId AND isGuest = 1)",
    )
    suspend fun deleteLanguageOfGuest(
        userId: String,
        languageCode: String,
    )

    /** Las palabras con cambios sin subir. Las que tienen el borrado pendiente esperan a que se decida. */
    @Query("SELECT id FROM words WHERE userId = :userId AND pendingRevision IS NOT NULL AND pendingDeletionAt IS NULL")
    suspend fun getPendingUploadIds(userId: String): List<String>

    /** De las palabras [ids], las que siguen teniendo cambios sin subir. */
    @Query(
        "SELECT * FROM words WHERE userId = :userId AND id IN (:ids) " +
            "AND pendingRevision IS NOT NULL AND pendingDeletionAt IS NULL",
    )
    suspend fun getPendingUploads(
        userId: String,
        ids: List<String>,
    ): List<WordEntity>

    /** Firestore ya tiene [sentRevision]. Si la palabra ha cambiado entretanto, sigue marcada para subir. */
    @Query(
        "UPDATE words SET remoteRevision = :sentRevision, " +
            "isContentDirty = CASE WHEN pendingRevision = :sentRevision THEN 0 ELSE isContentDirty END, " +
            "pendingRevision = CASE WHEN pendingRevision = :sentRevision THEN NULL ELSE pendingRevision END " +
            "WHERE userId = :userId AND id = :id",
    )
    suspend fun confirmUpload(
        userId: String,
        id: String,
        sentRevision: String,
    )
}

internal data class WordWithMatch(
    @Embedded val word: WordEntity,
    val isMatch: Boolean,
)

internal data class WordWithLastRating(
    @Embedded val word: WordEntity,
    /** `null` si no tiene ningún repaso con esa valoración. */
    val lastRatedAt: Long?,
)

@Dao
internal interface ReviewLogDao {
    @Insert
    suspend fun insert(reviewLog: ReviewLogEntity)

    /** Los que ya existen no los toca, y en su lugar devuelve -1. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMissing(reviewLogs: List<ReviewLogEntity>): List<Long>

    /** Los repasos de una palabra no borrada, en el orden en que se aplican al SRS. */
    @Query(
        "SELECT review_logs.* FROM review_logs JOIN words ON words.id = review_logs.wordId " +
            "WHERE words.userId = :userId AND words.id = :wordId " +
            "AND words.deletedAt IS NULL AND words.pendingDeletionAt IS NULL " +
            "ORDER BY review_logs.reviewedAt, review_logs.id",
    )
    suspend fun getForWord(
        userId: String,
        wordId: String,
    ): List<ReviewLogEntity>

    /** Los repasos de una palabra, esté como esté, en el orden en que se aplican al SRS. Solo para sincronizar. */
    @Query("SELECT * FROM review_logs WHERE wordId = :wordId ORDER BY reviewedAt, id")
    suspend fun getStored(wordId: String): List<ReviewLogEntity>

    @Query("DELETE FROM review_logs WHERE wordId = :wordId")
    suspend fun deleteOfWord(wordId: String)

    /** Los repasos sin subir de estas palabras, en el orden en que se aplican al SRS. */
    @Query("SELECT * FROM review_logs WHERE isSynced = 0 AND wordId IN (:wordIds) ORDER BY reviewedAt, id")
    suspend fun getUnsynced(wordIds: List<String>): List<ReviewLogEntity>

    @Query("UPDATE review_logs SET isSynced = 1 WHERE id IN (:ids)")
    suspend fun markSynced(ids: List<String>)

    /** Elimina los repasos de las palabras pendientes de borrar. */
    @Query(
        "DELETE FROM review_logs WHERE wordId IN " +
            "(SELECT id FROM words WHERE userId = :userId AND deletedAt IS NULL AND pendingDeletionAt IS NOT NULL)",
    )
    suspend fun deleteOfPendingDeletions(userId: String)

    /** Elimina los repasos de todas las palabras de un idioma. */
    @Query(
        "DELETE FROM review_logs WHERE wordId IN " +
            "(SELECT id FROM words WHERE userId = :userId AND languageCode = :languageCode)",
    )
    suspend fun deleteOfLanguage(
        userId: String,
        languageCode: String,
    )
}

@Dao
internal interface SyncStateDao {
    @Insert
    suspend fun insert(syncState: SyncStateEntity)

    /** Si ya existe, no la toca. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfMissing(syncState: SyncStateEntity)

    @Query("UPDATE sync_state SET wordsCursor = :cursor WHERE userId = :userId")
    suspend fun setWordsCursor(
        userId: String,
        cursor: Long,
    )

    @Query("UPDATE sync_state SET languagesCursor = :cursor WHERE userId = :userId")
    suspend fun setLanguagesCursor(
        userId: String,
        cursor: Long,
    )

    @Query("SELECT * FROM sync_state WHERE userId = :userId")
    suspend fun get(userId: String): SyncStateEntity?
}
