package com.translateme.alvaro.domain.srs

/** Valores configurables del repaso espaciado. */
data class SrsConfig(
    /** Días de estabilidad desde los que una palabra en repaso está dominada. */
    val masteredStabilityDays: Double = 21.0,
)
