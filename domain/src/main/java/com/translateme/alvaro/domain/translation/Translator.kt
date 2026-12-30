package com.translateme.alvaro.domain.translation

import javax.inject.Qualifier

/** Una forma de traducir. [from] y [to] son códigos de idioma de ML Kit. */
interface Translator {
    /** Si ahora no puede traducir, `Failure(UNAVAILABLE)`. */
    suspend fun translate(
        text: String,
        from: String,
        to: String,
    ): TranslationResult
}

/** El `Translator` que usa el Worker. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class Online

/** El `Translator` que usa los modelos descargados. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class OnDevice
