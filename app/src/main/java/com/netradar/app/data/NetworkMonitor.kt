package com.netradar.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class LinkKind { WIFI, CELLULAR, ETHERNET, OTHER, OFFLINE }

data class NetworkSnapshot(
    val connected: Boolean = false,
    val validated: Boolean = false,
    val metered: Boolean = true,
    val kind: LinkKind = LinkKind.OFFLINE,
    val label: String = "بدون اتصال"
)

class NetworkMonitor(context: Context) : AutoCloseable {
    private val manager = context.getSystemService(ConnectivityManager::class.java)
    private val _state = MutableStateFlow(readSnapshot())
    val state = _state.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = refresh()
        override fun onLost(network: Network) = refresh()
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = refresh()
    }

    init {
        runCatching {
            manager.registerNetworkCallback(NetworkRequest.Builder().build(), callback)
        }
    }

    override fun close() { runCatching { manager.unregisterNetworkCallback(callback) } }

    private fun refresh() { _state.value = readSnapshot() }

    @Suppress("DEPRECATION")
    private fun readSnapshot(): NetworkSnapshot {
        val network = manager.activeNetwork ?: return NetworkSnapshot()
        val caps = manager.getNetworkCapabilities(network) ?: return NetworkSnapshot()
        val connected = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val validated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val kind = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> LinkKind.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> LinkKind.CELLULAR
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> LinkKind.ETHERNET
            else -> LinkKind.OTHER
        }
        val label = when (kind) {
            LinkKind.WIFI -> "Wi-Fi"
            LinkKind.CELLULAR -> "داده همراه"
            LinkKind.ETHERNET -> "اترنت"
            LinkKind.OTHER -> "شبکه فعال"
            LinkKind.OFFLINE -> "بدون اتصال"
        }
        return NetworkSnapshot(connected, validated, !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED), kind, label)
    }
}
