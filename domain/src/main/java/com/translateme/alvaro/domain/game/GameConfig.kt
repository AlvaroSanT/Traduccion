package com.translateme.alvaro.domain.game

import java.time.Duration

/** Valores configurables de las partidas. */
data class GameConfig(
    /** Vidas al empezar en Supervivencia. */
    val survivalLives: Int = 3,
    /** Tiempo al empezar en Contrarreloj. */
    val timeAttackDuration: Duration = Duration.ofSeconds(15),
    /** Lo que suma un acierto en Contrarreloj. */
    val timeAttackBonus: Duration = Duration.ofSeconds(3),
    /** Lo que se ve el resultado de cada respuesta. */
    val feedbackDuration: Duration = Duration.ofMillis(800),
)
