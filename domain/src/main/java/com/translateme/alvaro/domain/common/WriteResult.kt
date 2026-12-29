package com.translateme.alvaro.domain.common

/** Cómo ha acabado una escritura que no tiene fallos esperados. */
sealed interface WriteResult {
    data object Done : WriteResult

    data object Unexpected : WriteResult
}
