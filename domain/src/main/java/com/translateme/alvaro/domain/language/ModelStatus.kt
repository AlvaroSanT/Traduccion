package com.translateme.alvaro.domain.language

/** Cómo van los modelos que hacen falta para traducir un idioma sin conexión. */
enum class ModelStatus {
    /** Pedida y sin haber fallado. Empieza en cuanto hay conexión. */
    WAITING_FOR_CONNECTION,
    DOWNLOADING,
    READY,

    /** Ha fallado. Se reintenta sola, pero también puede pedirlo el usuario. */
    FAILED,
}
