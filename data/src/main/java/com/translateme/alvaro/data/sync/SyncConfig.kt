package com.translateme.alvaro.data.sync

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

internal data class SyncConfig(
    /** Documentos que se suben juntos. */
    val batchSize: Int = 100,
    /** Palabras que se bajan juntas la primera vez que se entra en un dispositivo. */
    val pageSize: Int = 500,
    /** Desde el último cambio hasta que se sube, para juntar varios seguidos. */
    val uploadDelay: Duration = 5.seconds,
    /** Lo que se espera a que Firestore responda a una petición. */
    val responseTimeout: Duration = 30.seconds,
    /** Espera antes del primer reintento. Se dobla en cada uno. */
    val firstRetryDelay: Duration = 30.seconds,
)
