package com.translateme.alvaro.data.vocabulary

import com.translateme.alvaro.data.local.WordEntity
import com.translateme.alvaro.domain.srs.SrsState
import com.translateme.alvaro.domain.vocabulary.Word
import java.time.Instant

internal fun WordEntity.toDomain() =
    Word(
        id = id,
        languageCode = languageCode,
        term = term,
        normalizedTerm = normalizedTerm,
        searchTerm = searchTerm,
        translation = translation,
        normalizedTranslation = normalizedTranslation,
        partOfSpeech = partOfSpeech,
        createdAt = Instant.ofEpochMilli(createdAt),
        updatedAt = Instant.ofEpochMilli(updatedAt),
        srs =
            SrsState(
                due = Instant.ofEpochMilli(due),
                stability = stability,
                difficulty = difficulty,
                reps = reps,
                lapses = lapses,
                fsrsState = fsrsState,
                lastReviewAt = lastReviewAt?.let(Instant::ofEpochMilli),
            ),
    )

/** Una palabra que Firestore todavía no conoce: queda marcada para subir con [pendingRevision]. */
internal fun Word.toNewEntity(
    userId: String,
    pendingRevision: String?,
) = WordEntity(
    id = id,
    userId = userId,
    languageCode = languageCode,
    term = term,
    normalizedTerm = normalizedTerm,
    searchTerm = searchTerm,
    translation = translation,
    normalizedTranslation = normalizedTranslation,
    partOfSpeech = partOfSpeech,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
    deletedAt = null,
    pendingDeletionAt = null,
    isContentDirty = true,
    remoteRevision = null,
    pendingRevision = pendingRevision,
    due = srs.due.toEpochMilli(),
    lastReviewAt = srs.lastReviewAt?.toEpochMilli(),
    stability = srs.stability,
    difficulty = srs.difficulty,
    reps = srs.reps,
    lapses = srs.lapses,
    fsrsState = srs.fsrsState,
)

/** Con los textos, el tipo y la fecha de cambio de [word]. */
internal fun WordEntity.withContent(word: Word) =
    copy(
        term = word.term,
        normalizedTerm = word.normalizedTerm,
        searchTerm = word.searchTerm,
        translation = word.translation,
        normalizedTranslation = word.normalizedTranslation,
        partOfSpeech = word.partOfSpeech,
        updatedAt = word.updatedAt.toEpochMilli(),
    )

internal fun WordEntity.withSrs(srs: SrsState) =
    copy(
        due = srs.due.toEpochMilli(),
        lastReviewAt = srs.lastReviewAt?.toEpochMilli(),
        stability = srs.stability,
        difficulty = srs.difficulty,
        reps = srs.reps,
        lapses = srs.lapses,
        fsrsState = srs.fsrsState,
    )

/** Lo que queda de una palabra borrada: sin textos ni tipo, y marcada para subir con [pendingRevision]. */
internal fun WordEntity.toTombstone(
    deletedAt: Long,
    pendingRevision: String?,
) = copy(
    term = "",
    normalizedTerm = "",
    searchTerm = "",
    translation = "",
    normalizedTranslation = "",
    partOfSpeech = null,
    updatedAt = deletedAt,
    deletedAt = deletedAt,
    pendingDeletionAt = null,
    isContentDirty = true,
    pendingRevision = pendingRevision,
)
