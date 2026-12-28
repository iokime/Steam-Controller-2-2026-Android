package io.github.iokime.padorbit.controller

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import io.github.iokime.padorbit.R
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal class PadError(val text: Int) : Exception()

internal data class PadState(
    val message: Int = R.string.pad_idle,
    val running: Boolean = false,
    val input: Ibex? = null,
    val reports: Long = 0,
    val deviceId: Int? = null,
    val mouse: MouseStatus = MouseStatus.OFF,
)

internal fun Context.padPrefs() = getSharedPreferences("controller", Context.MODE_PRIVATE)

internal fun Context.trackpadOptions() = with(padPrefs()) {
    TrackpadOptions(enabled = getBoolean("mouse", true), speed = getInt("mouse_speed", 100)
        .coerceIn(TrackpadOptions.MIN_SPEED, TrackpadOptions.MAX_SPEED))
}

internal fun Context.bindings(): Bindings = buildMap {
    for (p in Paddle.entries) {
        val name = padPrefs().getString(p.name, null)
        Xbox.entries.firstOrNull { it.name == name }?.let { put(p, it) }
    }
}

class ControllerService : Service() {
    internal companion object {
        const val ADDRESS = "address"
        const val PORT = "port"
        val trackpads = MutableStateFlow(TrackpadOptions())
        @Volatile var calibration = Calibration()
        const val AUTO = "io.github.iokime.padorbit.controller.AUTO"
        const val DISCOVER = -1
        var autoAddress: String? = null
            private set
        private const val STOP = "io.github.iokime.padorbit.controller.STOP"
        private const val CHANNEL = "controller"
        private const val ID = 3903
        private val mutable = MutableStateFlow(PadState())
        val state = mutable.asStateFlow()
        @Volatile var mapping: Bindings = emptyMap()
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var session: Job? = null

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null || intent.action == STOP) {
            if (intent?.action == STOP) AutoXbox.pause(this)
            session?.cancel()
            if (session == null) stopSelf()
            return START_NOT_STICKY
        }
        if (session != null) return START_NOT_STICKY
        val address = intent.getStringExtra(ADDRESS)
        val port = intent.getIntExtra(PORT, 0)
        val automatic = intent.action == AUTO
        if (automatic && !AutoXbox.target(this).canStart(address, AutoXbox.allowed(this), false, false)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (port != 0 && debuggingRestricted()) {
            mutable.value = PadState(R.string.pad_restricted)
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            check(address != null && checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED)
            showNotification(if (port == DISCOVER) R.string.pad_discovering else R.string.pad_notification)
        } catch (_: Exception) {
            if (automatic && address != null) AutoXbox.notifyRetry(this, address, R.string.pad_auto_tap)
            mutable.value = PadState(R.string.pad_start_error)
            stopSelf()
            return START_NOT_STICKY
        }
        AutoXbox.clearNotice(this)
        autoAddress = address.takeIf { automatic }
        mapping = bindings()
        trackpads.value = trackpadOptions()
        calibration = savedCalibration()
        mutable.value = PadState(when (port) {
            0 -> R.string.pad_open_ble
            DISCOVER -> R.string.pad_discovering
            else -> R.string.pad_open_adb
        }, true)
        session = scope.launch {
            var result = R.string.pad_idle
            try {
                withContext(Dispatchers.IO) {
                    try {
                        runSession(address, port)
                    } catch (e: PadError) {
                        // The network and adbd may still be starting when Bluetooth reconnects.
                        if (!automatic || e.text != R.string.pad_adb_error) throw e
                        delay(1500)
                        ensureActive()
                        if (!AutoXbox.allowed(this@ControllerService)) throw PadError(R.string.pad_restricted)
                        mutable.value = PadState(R.string.pad_discovering, true)
                        runSession(address, DISCOVER)
                    }
                }
            } catch (_: CancellationException) {
                // User requested Stop, or the service is being destroyed.
            } catch (e: PadError) {
                result = e.text
            } catch (_: Exception) {
                result = if (port != 0) R.string.pad_adb_error else R.string.pad_ble_error
            } catch (_: LinkageError) {
                result = R.string.pad_adb_error
            } finally {
                if (scope.isActive) {
                    mutable.value = PadState(result)
                    autoAddress = null
                    session = null
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    if (automatic) {
                        when (result) {
                            R.string.pad_adb_error -> AutoXbox.notifyRetry(this@ControllerService, address, R.string.pad_auto_debug)
                            R.string.pad_registration_error, R.string.pad_no_data, R.string.pad_no_valve ->
                                AutoXbox.notifyRetry(this@ControllerService, address, result)
                        }
                    }
                    stopSelf()
                }
            }
        }
        return START_NOT_STICKY
    }

    private fun showNotification(text: Int, update: Boolean = false) {
        val manager = getSystemService(NotificationManager::class.java)!!
        manager.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.pad_title),
            NotificationManager.IMPORTANCE_LOW))
        val stop = PendingIntent.getService(this, ID, Intent(this, ControllerService::class.java).setAction(STOP),
            PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_pad)
            .setContentTitle(getString(R.string.pad_title))
            .setContentText(getString(text))
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .addAction(R.drawable.ic_stop, getString(R.string.pad_stop), stop)
            .build()
        if (!update) {
            startForeground(ID, notification)
        } else if (manager.areNotificationsEnabled() && (
                android.os.Build.VERSION.SDK_INT < 33 ||
                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                )) {
            runCatching { manager.notify(ID, notification) }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun runSession(address: String, port: Int) {
        val adapter = getSystemService(BluetoothManager::class.java)?.adapter
        val device = adapter?.bondedDevices?.find { it.address == address } ?: throw PadError(R.string.pad_ble_error)
        val encoder = Uinput()
        val adb = if (port != 0) LocalAdb(this) else null
        adb.use {
            if (adb != null) {
                val prefs = padPrefs()
                enableWirelessDebugging(this)
                val actual = port.takeUnless { it == DISCOVER }
                    ?: findAdbPort(this) { AdbDiscovery(this).find(AdbEndpoint.CONNECT) }
                    ?: prefs.getString("port", null)?.asPort()
                    ?: throw PadError(R.string.pad_adb_error)
                currentCoroutineContext().ensureActive()
                mutable.value = PadState(R.string.pad_open_adb, true)
                try {
                    adb.start(actual, encoder.register())
                } catch (e: CancellationException) {
                    throw e
                } catch (e: PadError) {
                    throw e
                } catch (_: Exception) {
                    throw PadError(R.string.pad_adb_error)
                }
                prefs.edit().putString("port", actual.toString()).apply()
            }
            currentCoroutineContext().ensureActive()
            mutable.value = PadState(R.string.pad_open_ble, true)
            IbexConnection().use { ble ->
                try {
                    ble.open(this, device)
                } catch (_: SecurityException) {
                    throw PadError(R.string.pad_ble_error)
                }
                forwardReports(ble, adb, encoder)
            }
        }
    }

    private suspend fun forwardReports(ble: IbexConnection, adb: LocalAdb?, encoder: Uinput) = coroutineScope {
        val taps = SystemTaps()
        // The button press itself can wake the Thor, so "just woke" must count as a wake request.
        val power = getSystemService(android.os.PowerManager::class.java)!!
        var wokeAt = 0L
        val screenOn = object : android.content.BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                wokeAt = SystemClock.elapsedRealtime()
            }
        }
        registerReceiver(screenOn, android.content.IntentFilter(Intent.ACTION_SCREEN_ON))
        val pointer = TrackpadSession(trackpads)
        val mouseJob = adb?.let { launch { pointer.run(it) } }
        var count = 0L
        var nextStatus = 0L
        var nextCheck = 0L
        val message = if (adb == null) R.string.pad_testing else R.string.pad_ready
        try {
            while (isActive) {
                val input = withTimeoutOrNull(if (count == 0L) 12000L else 3000L) {
                    ble.reports.receive()
                } ?: throw PadError(R.string.pad_no_data)
                val now = SystemClock.elapsedRealtime()
                if (adb != null && now >= nextCheck) {
                    if (!adb.alive()) throw PadError(R.string.pad_adb_error)
                    nextCheck = now + 1000
                }
                try {
                    adb?.send(encoder.frame(calibration.applyTo(input), mapping))
                    taps.command(input)?.let {
                        val asked = if (it != 'P') it
                            else if (!power.isInteractive || now - wokeAt < 2000) 'W' else 'Z'
                        adb?.systemKey(asked)
                    }
                } catch (_: java.io.IOException) {
                    throw PadError(R.string.pad_adb_error)
                }
                pointer.submit(input)
                count++
                if (count == 1L) withContext(Dispatchers.Main.immediate) {
                    showNotification(message, update = true)
                }
                // Report every button edge, including taps shorter than the analog refresh interval.
                if (now >= nextStatus || input.bits != mutable.value.input?.bits) {
                    if (count == 1L || mutable.subscriptionCount.value > 0) {
                        currentCoroutineContext().ensureActive()
                        mutable.value = PadState(message, true, input, count, adb?.padId, pointer.status)
                    }
                    nextStatus = now + 32
                }
            }
        } finally {
            unregisterReceiver(screenOn)
            mouseJob?.cancel()
        }
    }

    override fun onDestroy() {
        scope.cancel()
        autoAddress = null
        if (mutable.value.running) mutable.value = PadState()
        super.onDestroy()
    }
}

/**
 * Short taps: Steam is Home, three dots is Back, both together is Power (sleep or wake). A tap is
 * decided on release. Holding both for three seconds shuts the Thor down. Holding one alone, or
 * using another button, does nothing.
 */
private class SystemTaps {
    private var since = 0L
    private var steam = false
    private var dots = false
    private var other = false
    private var bothSince = 0L
    private var shutDown = false

    fun command(input: Ibex): Char? {
        val steamDown = input.pressed(Xbox.GUIDE)
        val dotsDown = input.pressed(Ibex.QUICK_ACCESS)
        if (steamDown || dotsDown) {
            if (!steam && !dots) {
                since = android.os.SystemClock.uptimeMillis()
                other = false
                bothSince = 0L
                shutDown = false
            }
            steam = steam || steamDown
            dots = dots || dotsDown
            if (Xbox.entries.any { it != Xbox.GUIDE && input.pressed(it) }) other = true
            val now = android.os.SystemClock.uptimeMillis()
            if (!(steamDown && dotsDown)) {
                bothSince = 0L
            } else if (bothSince == 0L) {
                bothSince = now
            } else if (!shutDown && !other && now - bothSince >= 3000) {
                shutDown = true
                return 'S'
            }
            return null
        }
        if (!steam && !dots) return null
        val command = if (steam && dots) 'P' else if (steam) 'H' else 'B'
        steam = false
        dots = false
        return command.takeIf { !other && android.os.SystemClock.uptimeMillis() - since < 700 }
    }
}