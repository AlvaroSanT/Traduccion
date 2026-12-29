package com.translateme.alvaro.data.common

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.translateme.alvaro.domain.common.Connectivity

internal class AndroidConnectivity(
    private val manager: ConnectivityManager,
) : Connectivity {
    /** `VALIDATED` descarta una wifi que está conectada pero no llega a internet. */
    override fun isConnected(): Boolean {
        val network = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        return network.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
            network.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }
}
