package com.translateme.alvaro.domain.srs

/** Cuánto domina el usuario una palabra: lo que se le muestra y por lo que filtra. */
enum class MasteryLevel { NEW, LEARNING, REVIEW, MASTERED }

fun SrsState.masteryLevel(config: SrsConfig): MasteryLevel =
    when (fsrsState) {
        FsrsState.NEW -> MasteryLevel.NEW
        FsrsState.LEARNING, FsrsState.RELEARNING -> MasteryLevel.LEARNING
        FsrsState.REVIEW -> if (stability < config.masteredStabilityDays) MasteryLevel.REVIEW else MasteryLevel.MASTERED
    }
