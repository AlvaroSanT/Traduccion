package com.translateme.alvaro.domain.language

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** Hace como si [downloaded] fueran los modelos descargados y apunta lo que se le pide. [onDownload] se ejecuta antes. */
class FakeModelRepository(
    var downloaded: Set<String> = setOf("en"),
) : ModelRepository {
    /** El estado de cada par. Lo pone el test. */
    val statuses = MutableStateFlow(emptyMap<Pair<String, String>, ModelStatus>())
    val downloads = mutableListOf<Pair<String, String>>()
    val retries = mutableListOf<Pair<String, String>>()
    var onDownload: suspend () -> Unit = {}

    override fun observeStatus(
        from: String,
        to: String,
    ): Flow<ModelStatus?> = statuses.map { it[from to to] }

    override suspend fun downloadMissing(
        from: String,
        to: String,
    ): Int {
        onDownload()
        val missing = setOf(from, to) - downloaded
        if (missing.isNotEmpty()) downloads += from to to
        return missing.size
    }

    override suspend fun retryDownload(
        from: String,
        to: String,
    ) {
        onDownload()
        retries += from to to
    }
}
