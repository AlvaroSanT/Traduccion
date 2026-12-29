package com.translateme.alvaro.data.common

import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
class AndroidConnectivityTest {
    private val manager = RuntimeEnvironment.getApplication().getSystemService(ConnectivityManager::class.java)
    private val connectivity = AndroidConnectivity(manager)

    @Test
    fun `con una red que llega a internet hay conexion`() {
        setCapabilities(NetworkCapabilities.NET_CAPABILITY_INTERNET, NetworkCapabilities.NET_CAPABILITY_VALIDATED)

        assertTrue(connectivity.isConnected())
    }

    @Test
    fun `una wifi que no llega a internet no cuenta`() {
        setCapabilities(NetworkCapabilities.NET_CAPABILITY_INTERNET)

        assertFalse(connectivity.isConnected())
    }

    @Test
    fun `sin red no hay conexion`() {
        shadowOf(manager).setDefaultNetworkActive(false)
        shadowOf(manager).setActiveNetworkInfo(null)

        assertFalse(connectivity.isConnected())
    }

    private fun setCapabilities(vararg capabilities: Int) {
        val network = ShadowNetworkCapabilities.newInstance()
        capabilities.forEach { shadowOf(network).addCapability(it) }
        shadowOf(manager).setNetworkCapabilities(manager.activeNetwork, network)
    }
}
