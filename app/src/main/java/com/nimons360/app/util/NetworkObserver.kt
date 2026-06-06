package com.nimons360.app.util

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

enum class NetworkStatus { AVAILABLE, UNAVAILABLE }

@Singleton
class NetworkObserver @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val connectivityManager =
        context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _networkType = MutableStateFlow(resolveNetworkType())
    val networkType: StateFlow<String> = _networkType.asStateFlow()

    val networkStatus: Flow<NetworkStatus> = networkType
        .map { type ->
            if (type == NETWORK_NONE) NetworkStatus.UNAVAILABLE else NetworkStatus.AVAILABLE
        }
        .distinctUntilChanged()

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = refreshNetworkType()
        override fun onLost(network: Network) = refreshNetworkType()
        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) =
            refreshNetworkType()
    }

    init {
        connectivityManager.registerDefaultNetworkCallback(networkCallback)
    }

    fun isConnected(): Boolean = networkType.value != NETWORK_NONE

    fun getNetworkType(): String = networkType.value

    private fun refreshNetworkType() {
        _networkType.value = resolveNetworkType()
    }

    private fun resolveNetworkType(): String {
        val capabilities = connectivityManager.activeNetwork
            ?.let { connectivityManager.getNetworkCapabilities(it) }
            ?.takeIf { it.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) }
            ?: return NETWORK_NONE
        return when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NETWORK_WIFI
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NETWORK_MOBILE
            else -> NETWORK_NONE
        }
    }

    private companion object {
        const val NETWORK_WIFI = "wifi"
        const val NETWORK_MOBILE = "mobile"
        const val NETWORK_NONE = "none"
    }
}
