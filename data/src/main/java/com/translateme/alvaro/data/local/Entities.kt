package com.translateme.alvaro.data.local

import androidx.room3.Entity
import androidx.room3.ForeignKey
import androidx.room3.Index
import androidx.room3.PrimaryKey
import com.translateme.alvaro.domain.game.GameMode
import com.translateme.alvaro.domain.srs.FsrsState
import com.translateme.alvaro.domain.srs.Rating
import com.translateme.alvaro.domain.vocabulary.PartOfSpeech

// Fechas en milisegundos UTC. Todo cuelga de `users`: borrar su fila borra lo demás en cascada.

@Entity(tableName = "users")
internal data class UserEntity(
    /** `uid` de Firebase. */
    @PrimaryKey val id: String,
    val isGuest: Boolean,
)

@Entity(
    tableName = "study_languages",
    primaryKeys = ["userId", "languageCode"],
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class StudyLanguageEntity(
    val userId: String,
    val languageCode: String,
    val addedAt: Long,
    /** Cambia cuando el usuario elige el idioma. */
    val updatedAt: Long,
    val isDirty: Boolean,
    /** Su vocabulario remoto ya se ha bajado, o el idioma se creó en este dispositivo. */
    val isDownloaded: Boolean,
)

@Entity(
    tableName = "words",
    foreignKeys = [
        ForeignKey(
            entity = StudyLanguageEntity::class,
            parentColumns = ["userId", "languageCode"],
            childColumns = ["userId", "languageCode"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("userId", "languageCode"), Index("userId", "pendingRevision")],
)
internal data class WordEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val languageCode: String,
    val term: String,
    val normalizedTerm: String,
    val searchTerm: String,
    val translation: String,
    val normalizedTranslation: String,
    val partOfSpeech: PartOfSpeech?,
    val createdAt: Long,
    val updatedAt: Long,
    /** Borrado definitivo (tombstone). */
    val deletedAt: Long?,
    /** Borrado que aún se puede deshacer. Solo local. */
    val pendingDeletionAt: Long?,
    /** Contenido o borrado sin subir. */
    val isContentDirty: Boolean,
    /** Última revisión que sabemos que tiene Firestore. */
    val remoteRevision: String?,
    /** Cambia con cada cambio local sin subir. `null` si está al día. */
    val pendingRevision: String?,
    val due: Long,
    val lastReviewAt: Long?,
    val stability: Double,
    val difficulty: Double,
    val reps: Int,
    val lapses: Int,
    val fsrsState: FsrsState,
)

@Entity(
    tableName = "review_logs",
    foreignKeys = [
        ForeignKey(
            entity = WordEntity::class,
            parentColumns = ["id"],
            childColumns = ["wordId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("wordId", "reviewedAt"), Index("isSynced")],
)
internal data class ReviewLogEntity(
    @PrimaryKey val id: String,
    val wordId: String,
    val rating: Rating,
    /** Hora de la respuesta, no la de guardarla. */
    val reviewedAt: Long,
    val gameMode: GameMode,
    val isSynced: Boolean,
)

@Entity(
    tableName = "sync_state",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
internal data class SyncStateEntity(
    @PrimaryKey val userId: String,
    /** UUID aleatorio de esta instalación. */
    val deviceId: String,
    /** Los cursores van en microsegundos, la precisión de Firestore. */
    val wordsCursor: Long?,
    val languagesCursor: Long?,
)
