package com.translateme.alvaro.domain.common

/** Un reloj que nunca retrocede y que también cuenta con el dispositivo en reposo. Solo sirve para medir. */
fun interface MonotonicClock {
    fun elapsedMillis(): Long
}
