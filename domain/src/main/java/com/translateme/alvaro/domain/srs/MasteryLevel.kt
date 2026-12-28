package com.translateme.alvaro.domain.srs

/** Cuánto domina el usuario una palabra: lo que se le muestra y por lo que filtra. */
enum class MasteryLevel { NEW, LEARNING, REVIEW, MASTERED }

/** Días de estabilidad desde los que una palabra en repaso está dominada. */
const val MASTERED_STABILITY_DAYS = 21.0

val SrsState.masteryLevel: MasteryLevel
    get() =
        when (fsrsState) {
            FsrsState.NEW -> MasteryLevel.NEW
            FsrsState.LEARNING, FsrsState.RELEARNING -> MasteryLevel.LEARNING
            FsrsState.REVIEW -> if (stability < MASTERED_STABILITY_DAYS) MasteryLevel.REVIEW else MasteryLevel.MASTERED
        }
