package com.translateme.alvaro.data.language

import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.nl.translate.TranslateRemoteModel
import kotlinx.coroutines.tasks.await

/** Lo que se usa de ML Kit para tener los modelos. El inglés siempre está: viene con la biblioteca. */
internal interface ModelClient {
    suspend fun isDownloaded(languageCode: String): Boolean

    /** Espera a que termine. Cancelar la corrutina no la detiene: al pedirla otra vez, sigue donde iba. */
    suspend fun download(languageCode: String)
}

/** De los dos idiomas del par, los que aún no están. */
internal suspend fun ModelClient.missing(
    from: String,
    to: String,
): List<String> = setOf(from, to).filterNot { isDownloaded(it) }

internal class MlKitModelClient(
    private val manager: RemoteModelManager,
) : ModelClient {
    override suspend fun isDownloaded(languageCode: String): Boolean = manager.isModelDownloaded(model(languageCode)).await()

    override suspend fun download(languageCode: String) {
        // Sin condiciones, vale cualquier red.
        manager.download(model(languageCode), DownloadConditions.Builder().build()).await()
    }

    private fun model(languageCode: String) = TranslateRemoteModel.Builder(languageCode).build()
}
