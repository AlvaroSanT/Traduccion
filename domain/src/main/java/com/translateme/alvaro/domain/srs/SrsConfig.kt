package com.translateme.alvaro.domain.srs

import java.time.Duration

/** Valores configurables del repaso espaciado. */
data class SrsConfig(
    /** Días de estabilidad desde los que una palabra en repaso está dominada. */
    val masteredStabilityDays: Double = 21.0,
    /** Lo que tarda en volver a tocar una palabra fallada. */
    val relearningStep: Duration = Duration.ofMinutes(10),
    /** Dos repasos más juntos que esto son del mismo día: un segundo acierto no cuenta. */
    val sameDayWindow: Duration = Duration.ofHours(12),
)
