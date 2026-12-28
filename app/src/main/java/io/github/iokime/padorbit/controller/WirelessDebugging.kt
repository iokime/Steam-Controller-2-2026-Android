package io.github.iokime.padorbit.controller

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.Settings
import android.util.Log
import java.net.InetSocketAddress
import java.net.Socket
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive

private const val TAG = "PadWireless"
private const val SETTING = "adb_wifi_enabled"

/**
 * Turns Wireless debugging back on (the Thor switches it off at every restart). Needs
 * WRITE_SECURE_SETTINGS, granted once with `pm grant`; without it nothing changes.
 */
internal suspend fun enableWirelessDebugging(context: Context) {
    if (context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) != PackageManager.PERMISSION_GRANTED) return
    val resolver = context.contentResolver
    if (Settings.Global.getInt(resolver, SETTING, 0) == 1) return
    // Android switches it straight off again while Wi-Fi is still connecting, so keep trying a while.
    repeat(10) {
        runCatching { Settings.Global.putInt(resolver, SETTING, 1) }
        delay(3000)
        if (Settings.Global.getInt(resolver, SETTING, 0) == 1) {
            Log.i(TAG, "Wireless debugging switched on")
            return
        }
    }
    Log.w(TAG, "Wireless debugging would not stay on")
}

/** The connection port changes on each restart and mDNS discovery does not work on the Thor. */
internal suspend fun findAdbPort(context: Context, discover: suspend () -> Int?): Int? {
    fun usable(port: Int) = runCatching { LocalAdb(context).use { it.answers(port) } }.getOrDefault(false)
    val fromSystem = runCatching {
        ProcessBuilder("/system/bin/getprop", "service.adb.tls.port").start()
            .inputStream.bufferedReader().use { it.readText().trim().asPort() }
    }.getOrNull()
    if (fromSystem != null && usable(fromSystem)) return fromSystem
    discover()?.let { if (usable(it)) return it }
    // Last resort: see which local ports are listening, then ask each whether it is adbd.
    for (port in 30000..60999) {
        if (port % 1000 == 0) currentCoroutineContext().ensureActive()
        val open = runCatching {
            Socket().use { it.connect(InetSocketAddress("127.0.0.1", port), 50) }
        }.isSuccess
        if (open && usable(port)) {
            Log.i(TAG, "found the port by scanning")
            return port
        }
    }
    return null
}
