package com.translateme.alvaro.data.translation

import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

internal data class TranslationConfig(
    /** Para toda la traducción en el Worker: pedir el token, la petición y el reintento. */
    val timeout: Duration = 5.seconds,
)
