package com.translateme.alvaro.domain.account

data class Session(
    /** `uid` de Firebase. */
    val userId: String,
    val isGuest: Boolean,
)
