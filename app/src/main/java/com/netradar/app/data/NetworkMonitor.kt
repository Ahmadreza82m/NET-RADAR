package com.netradar.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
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
    private val appContext = context.applicationContext
    private val manager = appContext.getSystemService(ConnectivityManager::class.java)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var previous = readSnapshot()
    private val _state = MutableStateFlow(previous)
    val state = _state.asStateFlow()

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = refresh()
        override fun onLost(network: Network) = refresh()
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = refresh()
    }

    init {
        runCatching { manager.registerNetworkCallback(NetworkRequest.Builder().build(), callback) }
    }

    override fun close() {
        runCatching { manager.unregisterNetworkCallback(callback) }
        ioScope.cancel()
    }

    private fun refresh() {
        val current = readSnapshot()
        val old = previous
        previous = current
        _state.value = current
        val event = when {
            !old.connected && current.connected -> NetworkEventType.CONNECTED
            old.connected && !current.connected -> NetworkEventType.DISCONNECTED
            !old.validated && current.validated -> NetworkEventType.INTERNET_RESTORED
            old.validated && !current.validated -> NetworkEventType.INTERNET_LOST
            old.kind != current.kind -> NetworkEventType.NETWORK_CHANGED
            else -> null
        }
        if (event != null) {
            val detail = when (event) {
                NetworkEventType.CONNECTED -> "اتصال شبکه برقرار شد."
                NetworkEventType.DISCONNECTED -> "اتصال شبکه قطع شد."
                NetworkEventType.INTERNET_RESTORED -> "دسترسی اینترنت دوباره تأیید شد."
                NetworkEventType.INTERNET_LOST -> "اینترنت روی شبکه فعال تأیید نمی‌شود."
                NetworkEventType.NETWORK_CHANGED -> "نوع اتصال از ${old.label} به ${current.label} تغییر کرد."
                NetworkEventType.QUALITY_DEGRADED -> "کیفیت پاسخ‌گویی مقصدهای آزمایشی افت کرده است."
                NetworkEventType.QUALITY_RECOVERED -> "کیفیت پاسخ‌گویی مقصدهای آزمایشی بهبود یافته است."
            }
            ioScope.launch { runCatching { NetworkEventStore(appContext).use { it.record(event, current, detail) } } }
        }
    }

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
