package com.example.hifa.franco.calegari.core.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

interface ConnectivityObserver {
    val isOnline: StateFlow<Boolean>
    val reconnectedEvents: SharedFlow<Unit>
    fun isCurrentlyOnline(): Boolean
}

class AndroidNetworkMonitor(
    context: Context
) : ConnectivityObserver {

    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val _isOnline = MutableStateFlow(computeOnlineNow())
    override val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

    private val _reconnectedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    override val reconnectedEvents: SharedFlow<Unit> = _reconnectedEvents.asSharedFlow()

    @Volatile
    private var lastReconnectEmitAtMs: Long = 0L

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            updateState(explicitOnline = true)
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            val capable = hasUsableInternet(networkCapabilities)
            updateState(explicitOnline = capable)
        }

        override fun onLost(network: Network) {
            // Al cambiar de Wi-Fi a datos móviles, otra red puede estar ya activa.
            updateState(explicitOnline = computeOnlineNow())
        }

        override fun onUnavailable() {
            updateState(explicitOnline = false)
        }
    }

    init {
        runCatching {
            connectivityManager?.registerDefaultNetworkCallback(networkCallback)
        }
    }

    override fun isCurrentlyOnline(): Boolean {
        val current = computeOnlineNow()
        if (current != _isOnline.value) {
            updateState(explicitOnline = current)
        }
        return current
    }

    private fun updateState(explicitOnline: Boolean) {
        val wasOnline = _isOnline.value
        _isOnline.value = explicitOnline
        if (!wasOnline && explicitOnline) {
            val now = System.currentTimeMillis()
            if (now - lastReconnectEmitAtMs >= RECONNECT_DEBOUNCE_MS) {
                lastReconnectEmitAtMs = now
                _reconnectedEvents.tryEmit(Unit)
            }
        }
    }

    private fun computeOnlineNow(): Boolean {
        val cm = connectivityManager ?: return true
        return runCatching {
            val active = cm.activeNetwork ?: return@runCatching false
            val caps = cm.getNetworkCapabilities(active) ?: return@runCatching false
            hasUsableInternet(caps)
        }.getOrDefault(true)
    }

    private fun hasUsableInternet(caps: NetworkCapabilities): Boolean {
        val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val hasTransport = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
        return hasInternet && (isValidated || hasTransport)
    }

    companion object {
        private const val RECONNECT_DEBOUNCE_MS = 1_500L
    }
}
