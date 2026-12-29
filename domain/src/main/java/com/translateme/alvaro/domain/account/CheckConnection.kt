package com.translateme.alvaro.domain.account

import com.translateme.alvaro.domain.common.Connectivity
import javax.inject.Inject

class CheckConnection
    @Inject
    constructor(
        private val connectivity: Connectivity,
    ) {
        operator fun invoke(): Boolean = connectivity.isConnected()
    }
