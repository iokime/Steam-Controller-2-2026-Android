package io.github.iokime.padorbit.controller

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import androidx.annotation.RequiresApi
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import java.net.NetworkInterface

/** Short lived, scoped to one operation. Only the port of this Android device can leave here. */
internal class AdbDiscovery(context: Context) {
    private val manager = context.getSystemService(NsdManager::class.java)

    suspend fun find(endpoint: AdbEndpoint): Int? = withContext(Dispatchers.IO) {
        val nsd = manager ?: return@withContext null
        withTimeoutOrNull(4500L) {
            val found = Channel<NsdServiceInfo>(32)
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(type: String) = Unit
                override fun onDiscoveryStopped(type: String) { found.close() }
                override fun onStartDiscoveryFailed(type: String, error: Int) { found.close() }
                override fun onStopDiscoveryFailed(type: String, error: Int) { found.close() }
                override fun onServiceLost(info: NsdServiceInfo) = Unit
                override fun onServiceFound(info: NsdServiceInfo) {
                    if (endpoint.matches(info.serviceType)) found.trySend(info)
                }
            }
            try {
                nsd.discoverServices(endpoint.type, NsdManager.PROTOCOL_DNS_SD, listener)
                for (service in found) {
                    val port = if (Build.VERSION.SDK_INT >= 34) {
                        updatedPort(nsd, service, endpoint)
                    } else {
                        legacyPort(nsd, service, endpoint)
                    }
                    if (port != null) return@withTimeoutOrNull port
                }
                null
            } catch (e: CancellationException) {
                throw e
            } catch (_: RuntimeException) {
                // Some builds disable NSD. The last successful port and manual entry still work.
                null
            } finally {
                found.cancel()
                runCatching { nsd.stopServiceDiscovery(listener) }
            }
        }
    }

    private fun isLocal(address: java.net.InetAddress) =
        runCatching { NetworkInterface.getByInetAddress(address) != null }.getOrDefault(false)

    @RequiresApi(34)
    private suspend fun updatedPort(nsd: NsdManager, service: NsdServiceInfo, endpoint: AdbEndpoint): Int? {
        val updates = Channel<NsdServiceInfo>(Channel.CONFLATED)
        val listener = object : NsdManager.ServiceInfoCallback {
            override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) { updates.close() }
            override fun onServiceUpdated(info: NsdServiceInfo) { updates.trySend(info) }
            override fun onServiceLost() { updates.close() }
            override fun onServiceInfoCallbackUnregistered() { updates.close() }
        }
        try {
            nsd.registerServiceInfoCallback(service, { it.run() }, listener)
            return withTimeoutOrNull(1500L) {
                for (info in updates) {
                    val hosts = info.hostAddresses
                    if (hosts.isNotEmpty()) {
                        return@withTimeoutOrNull endpoint.localPort(service.serviceType, info.port, hosts, ::isLocal)
                    }
                }
                null
            }
        } finally {
            updates.cancel()
            runCatching { nsd.unregisterServiceInfoCallback(listener) }
        }
    }

    // Android 12–13 only permits a single outstanding resolve at a time.
    @Suppress("DEPRECATION")
    private suspend fun legacyPort(nsd: NsdManager, service: NsdServiceInfo, endpoint: AdbEndpoint): Int? {
        val result = CompletableDeferred<NsdServiceInfo?>()
        try {
            nsd.resolveService(service, object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, error: Int) { result.complete(null) }
                override fun onServiceResolved(info: NsdServiceInfo) { result.complete(info) }
            })
            val info = result.await() ?: return null
            return endpoint.localPort(service.serviceType, info.port, listOfNotNull(info.host), ::isLocal)
        } finally {
            result.cancel()
        }
    }
}
