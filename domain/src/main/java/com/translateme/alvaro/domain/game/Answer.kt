package com.translateme.alvaro.domain.game

import com.translateme.alvaro.domain.srs.Rating
import java.time.Instant

data class Answer(
    val question: Question,
    val rating: Rating,
    /** La hora de responder, o la de quedarse sin tiempo. */
    val answeredAt: Instant,
)
