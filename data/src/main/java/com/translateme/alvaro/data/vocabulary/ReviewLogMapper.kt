package com.translateme.alvaro.data.vocabulary

import com.translateme.alvaro.data.local.ReviewLogEntity
import com.translateme.alvaro.domain.srs.ReviewLog
import java.time.Instant

internal fun ReviewLogEntity.toDomain() =
    ReviewLog(
        id = id,
        wordId = wordId,
        rating = rating,
        reviewedAt = Instant.ofEpochMilli(reviewedAt),
        gameMode = gameMode,
    )

/** Un repaso que Firestore todavía no conoce. */
internal fun ReviewLog.toNewEntity() =
    ReviewLogEntity(
        id = id,
        wordId = wordId,
        rating = rating,
        reviewedAt = reviewedAt.toEpochMilli(),
        gameMode = gameMode,
        isSynced = false,
    )
