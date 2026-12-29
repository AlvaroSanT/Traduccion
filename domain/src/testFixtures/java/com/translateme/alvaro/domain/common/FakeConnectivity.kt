package com.translateme.alvaro.domain.common

class FakeConnectivity(
    var connected: Boolean = true,
) : Connectivity {
    override fun isConnected(): Boolean = connected
}
