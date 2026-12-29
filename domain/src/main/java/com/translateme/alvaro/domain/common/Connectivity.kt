package com.translateme.alvaro.domain.common

interface Connectivity {
    /** Si ahora mismo hay una red que llega a internet. */
    fun isConnected(): Boolean
}
