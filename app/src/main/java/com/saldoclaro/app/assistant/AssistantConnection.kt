package com.saldoclaro.app.assistant

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.callbackFlow

internal class AssistantConnection(context: Context) {
    private val manager = requireNotNull(context.getSystemService(ConnectivityManager::class.java))

    fun available(): Boolean = manager.activeNetwork?.let(manager::getNetworkCapabilities)
        ?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true

    val updates = callbackFlow {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) { trySend(available()) }
            override fun onLost(network: Network) { trySend(available()) }
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                if (network == manager.activeNetwork) {
                    trySend(capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
                }
            }
        }
        manager.registerDefaultNetworkCallback(callback)
        trySend(available())
        awaitClose { manager.unregisterNetworkCallback(callback) }
    }
}
