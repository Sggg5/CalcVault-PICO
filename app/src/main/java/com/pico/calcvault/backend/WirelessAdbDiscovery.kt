package com.pico.calcvault.backend

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.net.Inet4Address
import java.net.NetworkInterface
import java.util.Collections
import java.util.concurrent.Executors

data class DiscoveredEndpoint(
    val host: String,
    val port: Int,
    val serviceName: String
)

/**
 * Discovers local Android Wireless Debugging pairing (`_adb-tls-pairing._tcp.`)
 * and connect (`_adb-tls-connect._tcp.`) endpoints via NsdManager (mDNS).
 */
class WirelessAdbDiscovery(context: Context) {
    private val nsdManager = context.applicationContext.getSystemService(Context.NSD_SERVICE) as NsdManager
    private val executor = Executors.newSingleThreadExecutor()

    private val _pairingEndpoint = MutableStateFlow<DiscoveredEndpoint?>(null)
    val pairingEndpoint: StateFlow<DiscoveredEndpoint?> = _pairingEndpoint.asStateFlow()

    private val _connectEndpoint = MutableStateFlow<DiscoveredEndpoint?>(null)
    val connectEndpoint: StateFlow<DiscoveredEndpoint?> = _connectEndpoint.asStateFlow()

    private var isStarted = false
    private var pairingListener: NsdManager.DiscoveryListener? = null
    private var connectListener: NsdManager.DiscoveryListener? = null
    private val activeCallbacks = mutableListOf<Any>()

    fun start() {
        if (isStarted) return
        isStarted = true
        pairingListener = createDiscoveryListener(SERVICE_PAIRING) { _pairingEndpoint.value = it }
        connectListener = createDiscoveryListener(SERVICE_CONNECT) { _connectEndpoint.value = it }

        runCatching {
            nsdManager.discoverServices(SERVICE_PAIRING, NsdManager.PROTOCOL_DNS_SD, pairingListener)
        }.onFailure {
            Log.w(TAG, "Failed to discover pairing service: ${it.message}")
        }
        runCatching {
            nsdManager.discoverServices(SERVICE_CONNECT, NsdManager.PROTOCOL_DNS_SD, connectListener)
        }.onFailure {
            Log.w(TAG, "Failed to discover connect service: ${it.message}")
        }
    }

    fun stop() {
        if (!isStarted) return
        isStarted = false
        pairingListener?.let { listener ->
            runCatching { nsdManager.stopServiceDiscovery(listener) }
        }
        connectListener?.let { listener ->
            runCatching { nsdManager.stopServiceDiscovery(listener) }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            for (cb in activeCallbacks) {
                if (cb is NsdManager.ServiceInfoCallback) {
                    runCatching { nsdManager.unregisterServiceInfoCallback(cb) }
                }
            }
        }
        activeCallbacks.clear()
        pairingListener = null
        connectListener = null
    }

    private fun createDiscoveryListener(
        expectedType: String,
        onResolved: (DiscoveredEndpoint?) -> Unit
    ): NsdManager.DiscoveryListener {
        return object : NsdManager.DiscoveryListener {
            override fun onStartDiscoveryFailed(serviceType: String?, errorCode: Int) {
                Log.w(TAG, "Start discovery failed ($serviceType): $errorCode")
            }

            override fun onStopDiscoveryFailed(serviceType: String?, errorCode: Int) {}
            override fun onDiscoveryStarted(serviceType: String?) {}
            override fun onDiscoveryStopped(serviceType: String?) {}

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                resolveService(serviceInfo, onResolved)
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                if (expectedType == SERVICE_PAIRING) {
                    if (_pairingEndpoint.value?.serviceName == serviceInfo.serviceName) {
                        _pairingEndpoint.value = null
                    }
                } else {
                    if (_connectEndpoint.value?.serviceName == serviceInfo.serviceName) {
                        _connectEndpoint.value = null
                    }
                }
            }
        }
    }

    private fun resolveService(
        serviceInfo: NsdServiceInfo,
        onResolved: (DiscoveredEndpoint?) -> Unit
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val callback = object : NsdManager.ServiceInfoCallback {
                override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {}

                override fun onServiceUpdated(updated: NsdServiceInfo) {
                    val host = updated.hostAddresses
                        .firstOrNull { it is Inet4Address }
                        ?.hostAddress
                        ?: return
                    if (!isOwnDeviceHost(host)) return
                    val port = updated.port
                    if (port in 1..65535) {
                        onResolved(DiscoveredEndpoint(host, port, updated.serviceName ?: ""))
                    }
                }

                override fun onServiceLost() {
                    onResolved(null)
                }

                override fun onServiceInfoCallbackUnregistered() {}
            }
            activeCallbacks.add(callback)
            runCatching {
                nsdManager.registerServiceInfoCallback(serviceInfo, executor, callback)
            }.onFailure {
                Log.w(TAG, "registerServiceInfoCallback failed: ${it.message}")
            }
        } else {
            @Suppress("DEPRECATION")
            runCatching {
                nsdManager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(info: NsdServiceInfo?, errorCode: Int) {}
                    override fun onServiceResolved(resolved: NsdServiceInfo) {
                        val host = resolved.host
                            ?.takeIf { it is Inet4Address }
                            ?.hostAddress
                            ?: return
                        if (!isOwnDeviceHost(host)) return
                        val port = resolved.port
                        if (port in 1..65535) {
                            onResolved(DiscoveredEndpoint(host, port, resolved.serviceName ?: ""))
                        }
                    }
                })
            }
        }
    }

    private fun isOwnDeviceHost(host: String): Boolean {
        if (host == "127.0.0.1") return true
        val ownIp = getOwnWlanIpv4() ?: return true
        return host == ownIp
    }

    private fun getOwnWlanIpv4(): String? {
        return runCatching {
            val interfaces = Collections.list(NetworkInterface.getNetworkInterfaces())
            for (iface in interfaces) {
                if (!iface.name.startsWith("wlan")) continue
                for (addr in Collections.list(iface.inetAddresses)) {
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        return@runCatching addr.hostAddress
                    }
                }
            }
            null
        }.getOrNull()
    }

    companion object {
        private const val TAG = "CalcVault"
        private const val SERVICE_PAIRING = "_adb-tls-pairing._tcp"
        private const val SERVICE_CONNECT = "_adb-tls-connect._tcp"
    }
}
