package com.sebasdiamont.veyra.core.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

private const val TAG = "VeyraConnectivity"

interface ConnectivityMonitor {
  val isOnline: StateFlow<Boolean>
}

object AlwaysOnlineConnectivityMonitor : ConnectivityMonitor {
  override val isOnline: StateFlow<Boolean> = MutableStateFlow(true).asStateFlow()
}

/**
 * Observes real network availability and internet validation via Android's [ConnectivityManager].
 * Registers its callback only while the application is in the foreground so no permanent
 * background listener or service stays active when Veyra is backgrounded.
 */
class AndroidConnectivityMonitor(
  context: Context,
) : ConnectivityMonitor {

  private val appContext = context.applicationContext
  private val connectivityManager: ConnectivityManager? =
    appContext.getSystemService(ConnectivityManager::class.java)

  private val networkValidationMap = ConcurrentHashMap<Network, Boolean>()
  private var isRegistered = false

  private val _isOnline = MutableStateFlow(computeIsOnline())
  override val isOnline: StateFlow<Boolean> = _isOnline.asStateFlow()

  private val networkCallback =
    object : ConnectivityManager.NetworkCallback() {
      override fun onAvailable(network: Network) {
        val validated =
          runCatching {
              connectivityManager?.getNetworkCapabilities(network).hasUsableInternet()
            }
            .getOrDefault(false)
        networkValidationMap[network] = validated
        refreshOnlineState()
      }

      override fun onCapabilitiesChanged(
        network: Network,
        networkCapabilities: NetworkCapabilities,
      ) {
        networkValidationMap[network] = networkCapabilities.hasUsableInternet()
        refreshOnlineState()
      }

      override fun onLost(network: Network) {
        networkValidationMap.remove(network)
        refreshOnlineState(losingNetwork = network)
      }

      override fun onUnavailable() {
        networkValidationMap.clear()
        _isOnline.value = false
      }
    }

  @Synchronized
  fun start() {
    if (isRegistered) {
      _isOnline.value = computeIsOnline()
      return
    }
    val manager = connectivityManager
    if (manager == null) {
      _isOnline.value = false
      return
    }
    runCatching {
        manager.registerDefaultNetworkCallback(networkCallback)
        isRegistered = true
      }
      .onFailure { error ->
        Log.w(TAG, "No se pudo registrar NetworkCallback en ConnectivityManager", error)
      }
    _isOnline.value = computeIsOnline()
  }

  @Synchronized
  fun stop() {
    if (!isRegistered) return
    runCatching { connectivityManager?.unregisterNetworkCallback(networkCallback) }
    networkValidationMap.clear()
    isRegistered = false
  }

  private fun refreshOnlineState(losingNetwork: Network? = null) {
    val mapHasOnline = networkValidationMap.values.any { it }
    _isOnline.value = mapHasOnline || computeIsOnline(excludedNetwork = losingNetwork)
  }

  private fun computeIsOnline(excludedNetwork: Network? = null): Boolean {
    val manager = connectivityManager ?: return false
    return runCatching {
        val activeNetwork = manager.activeNetwork ?: return@runCatching false
        if (excludedNetwork != null && activeNetwork == excludedNetwork) {
          return@runCatching false
        }
        manager.getNetworkCapabilities(activeNetwork).hasUsableInternet()
      }
      .getOrDefault(false)
  }
}

private fun NetworkCapabilities?.hasUsableInternet(): Boolean {
  if (this == null) return false
  return hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
    hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}
