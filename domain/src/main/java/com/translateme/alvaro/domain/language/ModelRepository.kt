package com.translateme.alvaro.domain.language

import kotlinx.coroutines.flow.Flow

/** Los modelos para traducir sin conexión. Hace falta uno por idioma. Los códigos son los de ML Kit. */
interface ModelRepository {
    /** `null` si falta alguno y nadie ha pedido la descarga de este par. */
    fun observeStatus(
        from: String,
        to: String,
    ): Flow<ModelStatus?>

    /** Pide los que falten, si no estaban ya pedidos, y devuelve cuántos son. No espera a que se descarguen. */
    suspend fun downloadMissing(
        from: String,
        to: String,
    ): Int

    /** Los pide otra vez desde cero, sin esperar al próximo reintento. */
    suspend fun retryDownload(
        from: String,
        to: String,
    )
}
