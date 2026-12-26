package io.github.iokime.padorbit.controller

import java.net.InetAddress

internal enum class AdbEndpoint(val type: String) {
    PAIR("_adb-tls-pairing._tcp"), CONNECT("_adb-tls-connect._tcp");

    fun matches(advertised: String?) = advertised?.trim('.')?.equals(type, ignoreCase = true) == true

    // An mDNS record is not an identity. Never pass a discovered host to the ADB client.
    fun localPort(
        advertised: String?, port: Int, addresses: List<InetAddress>, belongsHere: (InetAddress) -> Boolean,
    ): Int? {
        if (!matches(advertised) || port !in 1024..65535) return null
        return port.takeIf {
            addresses.any { host ->
                !host.isAnyLocalAddress && !host.isMulticastAddress && !host.isLoopbackAddress && belongsHere(host)
            }
        }
    }
}

// Explicit input wins. A previous connection port is a fallback only for connecting,
// never for the one-time pairing dialog. The caller persists only a working connection.
internal suspend fun AdbEndpoint.port(
    manual: Int?, remembered: Int?, discover: suspend (AdbEndpoint) -> Int?,
): Int? {
    if (manual != null) return manual.takeIf { it in 1024..65535 }
    val live = discover(this)?.takeIf { it in 1024..65535 }
    return live ?: remembered?.takeIf { this == AdbEndpoint.CONNECT && it in 1024..65535 }
}

internal data class AutoTarget(val address: String?, val paired: Boolean, val paused: Boolean) {
    fun matches(device: String?) = !address.isNullOrBlank() && address == device

    fun canStart(device: String?, allowed: Boolean, busy: Boolean, newConnection: Boolean) =
        matches(device) && paired && allowed && !busy && (newConnection || !paused)
}
