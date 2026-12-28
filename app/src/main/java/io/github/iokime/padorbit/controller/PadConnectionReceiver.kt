package io.github.iokime.padorbit.controller

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.UserManager
import androidx.core.app.NotificationCompat
import io.github.iokime.padorbit.R

internal fun Context.debuggingRestricted() = getSystemService(UserManager::class.java)
    ?.hasUserRestriction(UserManager.DISALLOW_DEBUGGING_FEATURES) == true

internal object AutoXbox {
    private const val TARGET = "auto_address"
    private const val PAUSED = "auto_paused"
    private const val NOTICE = 3904
    private const val CHANNEL = "controller_start"

    fun target(context: Context) = with(context.padPrefs()) {
        AutoTarget(getString(TARGET, null), getBoolean("paired", false), getBoolean(PAUSED, false))
    }

    fun allowed(context: Context) = !context.debuggingRestricted() &&
        context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    fun configure(context: Context, address: String?) {
        val prefs = context.padPrefs()
        if (address != null) check(allowed(context) && target(context).paired)
        val state = if (address == null) PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            else PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        context.packageManager.setComponentEnabledSetting(
            ComponentName(context, PadConnectionReceiver::class.java), state, PackageManager.DONT_KILL_APP,
        )
        prefs.edit().putString(TARGET, address).putBoolean(PAUSED, false).apply {
            if (address != null) putString("address", address)
        }.apply()
        clearNotice(context)
        if (address != null) resumeConnected(context)
    }

    fun pause(context: Context) {
        if (target(context).address != null) context.padPrefs().edit().putBoolean(PAUSED, true).apply()
        clearNotice(context)
    }

    // Covers enabling the switch with an already connected pad and returning from Wi-Fi settings.
    @SuppressLint("MissingPermission")
    fun resumeConnected(context: Context) {
        val target = target(context)
        val address = target.address ?: return
        if (!target.canStart(address, allowed(context), ControllerService.state.value.running, false)) return
        val connected = runCatching {
            context.getSystemService(BluetoothManager::class.java)
                ?.getConnectedDevices(BluetoothProfile.GATT)?.any { it.address == address } == true
        }.getOrDefault(false)
        if (connected) start(context, address)
    }

    fun connected(context: Context, address: String) {
        val target = target(context)
        if (!target.canStart(address, allowed(context), ControllerService.state.value.running, true)) return
        context.padPrefs().edit().putBoolean(PAUSED, false).apply()
        start(context, address)
    }

    private fun intent(context: Context, address: String) =
        Intent(context, ControllerService::class.java).apply {
            action = ControllerService.AUTO
            putExtra(ControllerService.ADDRESS, address)
            putExtra(ControllerService.PORT, ControllerService.DISCOVER)
        }

    private fun start(context: Context, address: String) {
        try {
            context.startForegroundService(intent(context, address))
        } catch (_: RuntimeException) {
            // OEM background start policy may require a user-initiated foreground start.
            notifyRetry(context, address, R.string.pad_auto_tap)
        }
    }

    @SuppressLint("MissingPermission")
    fun notifyRetry(context: Context, address: String, message: Int) {
        if (!target(context).canStart(address, allowed(context), false, false)) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (!manager.areNotificationsEnabled()) return
        runCatching {
            manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.pad_auto),
                NotificationManager.IMPORTANCE_DEFAULT))
            val retry = PendingIntent.getForegroundService(context, NOTICE, intent(context, address),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val text = context.getString(message)
            manager.notify(NOTICE, NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_pad)
                .setContentTitle(context.getString(R.string.pad_auto_retry))
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(retry)
                .build())
        }
    }

    fun clearNotice(context: Context) {
        context.getSystemService(NotificationManager::class.java)?.cancel(NOTICE)
    }
}

class PadConnectionReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action == Intent.ACTION_BOOT_COMPLETED) {
            // A controller that linked during boot sends no further signal, so try for it now.
            AutoXbox.target(context).address?.let { AutoXbox.connected(context, it) }
            return
        }
        if (action != BluetoothDevice.ACTION_ACL_CONNECTED && action != BluetoothDevice.ACTION_ACL_DISCONNECTED) return
        val device = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE) ?: return
        if (!AutoXbox.target(context).matches(device.address)) return
        if (action == BluetoothDevice.ACTION_ACL_CONNECTED) {
            AutoXbox.connected(context, device.address)
        } else {
            AutoXbox.clearNotice(context)
            if (ControllerService.autoAddress == device.address) {
                context.stopService(Intent(context, ControllerService::class.java))
            }
        }
    }
}
