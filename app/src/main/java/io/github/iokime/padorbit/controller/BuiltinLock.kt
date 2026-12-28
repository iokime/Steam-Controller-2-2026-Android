package io.github.iokime.padorbit.controller

import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.InputEvent
import android.view.KeyCharacterMap
import android.view.KeyEvent
import java.io.DataInputStream
import java.io.File
import java.io.FileDescriptor
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/**
 * Runs as the shell user through app_process. Holds the AYN Thor's built-in gamepad exclusively
 * (EVIOCGRAB) until stdin closes, so Android only sees the Steam Controller's pad. System buttons
 * that share that device (Home, Back, volume, app switch, mode) are passed on by injecting them.
 * The kernel releases the hold when this process ends for any reason.
 */
object BuiltinLock {
    private const val TAG = "BuiltinLock"
    private const val PAD = "Odin Controller"
    private val NAMES = setOf(PAD, "ODIN Station Virtual Mouse")
    private const val EVIOCGRAB = 0x40044590
    private const val IDLE_MS = 3000L
    private const val NONE = 0 // PointerIcon.TYPE_NULL
    private const val ARROW = 1000 // PointerIcon.TYPE_ARROW

    // Linux key code to Android key code, for the buttons that keep working.
    private val PASS = mapOf(
        102 to KeyEvent.KEYCODE_HOME,
        158 to KeyEvent.KEYCODE_BACK,
        114 to KeyEvent.KEYCODE_VOLUME_DOWN,
        115 to KeyEvent.KEYCODE_VOLUME_UP,
        580 to KeyEvent.KEYCODE_APP_SWITCH,
        316 to KeyEvent.KEYCODE_BUTTON_MODE,
    )

    @JvmStatic
    fun main(args: Array<String>) {
        val events = File("/sys/class/input").listFiles().orEmpty().mapNotNull {
            if (!it.name.startsWith("event")) return@mapNotNull null
            val name = runCatching { File(it, "device/name").readText().trim() }.getOrNull()
            if (name in NAMES) it.name to name else null
        }
        if (events.isEmpty()) return println("no built-in controller found")
        val os = Class.forName("android.system.Os")
        val open = os.getMethod("open", String::class.java, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
        val ioctl = os.declaredMethods.first { it.name == "ioctlInt" }.apply { isAccessible = true }
        for ((event, name) in events) {
            val fd = open.invoke(null, "/dev/input/$event", 0, 0) as FileDescriptor
            // The kernel only checks that the argument is non-zero, which a pointer always is.
            if (ioctl.parameterTypes.size == 2) {
                ioctl.invoke(null, fd, EVIOCGRAB)
            } else {
                val ref = ioctl.parameterTypes[2].getConstructor(Int::class.javaPrimitiveType).newInstance(1)
                ioctl.invoke(null, fd, EVIOCGRAB, ref)
            }
            println("locked $event")
            if (name == PAD) thread(isDaemon = true) { forward(fd) }
        }
        thread(isDaemon = true) { hideIdlePointer() }
        // PadOrbit writes a letter here for each system key its button taps ask for.
        while (true) {
            val command = System.`in`.read()
            if (command == -1) break
            if (command == 'S'.code) {
                Log.i(TAG, "shutting down")
                runCatching { ProcessBuilder("/system/bin/svc", "power", "shutdown").start() }
                    .onFailure { Log.w(TAG, "could not shut down", it) }
                continue
            }
            val key = when (command.toChar()) {
                'H' -> KeyEvent.KEYCODE_HOME
                'B' -> KeyEvent.KEYCODE_BACK
                'W' -> KeyEvent.KEYCODE_WAKEUP
                'Z' -> KeyEvent.KEYCODE_SLEEP
                else -> continue
            }
            Log.i(TAG, "system key $key")
            runCatching { press(key) }
        }
        runCatching { setPointer(ARROW) }
        exitProcess(0)
    }

    private fun press(key: Int) {
        val type = Class.forName("android.hardware.input.InputManager")
        val manager = type.getMethod("getInstance").invoke(null)
        val inject = type.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
        val now = SystemClock.uptimeMillis()
        for (action in intArrayOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) {
            inject.invoke(manager, KeyEvent(
                now, now, action, key, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, 0,
                KeyEvent.FLAG_FROM_SYSTEM, InputDevice.SOURCE_KEYBOARD,
            ), 0)
        }
    }

    private fun setPointer(type: Int) {
        val manager = Class.forName("android.hardware.input.InputManager")
        manager.getMethod("setPointerIconType", Int::class.javaPrimitiveType)
            .invoke(manager.getMethod("getInstance").invoke(null), type)
    }

    /** Android keeps a mouse pointer up for about 20 seconds; blank it soon after the trackpads stop. */
    private fun hideIdlePointer() {
        var watched: String? = null
        var movedAt = 0L
        var hidden = false
        val moved = java.util.concurrent.atomic.AtomicLong(0)
        while (true) {
            val node = File("/sys/class/input").listFiles().orEmpty().firstOrNull {
                it.name.startsWith("event") &&
                    runCatching { File(it, "device/name").readText().trim() }.getOrNull() == TrackpadMouse.NAME
            }?.name
            if (node != null && node != watched) {
                watched = node
                thread(isDaemon = true) {
                    runCatching {
                        DataInputStream(FileInputStream("/dev/input/$node")).use { input ->
                            val raw = ByteArray(24)
                            while (true) {
                                input.readFully(raw)
                                moved.set(SystemClock.uptimeMillis())
                                if (hidden) {
                                    hidden = false
                                    setPointer(ARROW)
                                }
                            }
                        }
                    }
                }
            }
            val last = moved.get()
            if (!hidden && last != 0L && last != movedAt && SystemClock.uptimeMillis() - last >= IDLE_MS) {
                movedAt = last
                hidden = true
                runCatching { setPointer(NONE) }.onFailure { Log.w(TAG, "could not hide the pointer", it) }
                Log.i(TAG, "pointer hidden")
            }
            Thread.sleep(250)
        }
    }

    private fun forward(fd: FileDescriptor) {
        val type = Class.forName("android.hardware.input.InputManager")
        val manager = type.getMethod("getInstance").invoke(null)
        val inject = type.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
        val input = DataInputStream(FileInputStream(fd))
        // struct input_event on 64-bit: 16 bytes of time, u16 type, u16 code, s32 value.
        val raw = ByteArray(24)
        val downAt = HashMap<Int, Long>()
        while (true) {
            input.readFully(raw)
            val data = ByteBuffer.wrap(raw).order(ByteOrder.nativeOrder())
            if (data.getShort(16).toInt() != 1) continue
            val code = data.getShort(18).toInt() and 0xffff
            val value = data.getInt(20)
            val key = PASS[code]
            if (value == 1) Log.i(TAG, "button $code " + if (key == null) "blocked" else "passed")
            if (key == null || value !in 0..1) continue
            val now = SystemClock.uptimeMillis()
            if (value == 1) downAt[code] = now
            val event = KeyEvent(
                downAt[code] ?: now, now, if (value == 1) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP,
                key, 0, 0, KeyCharacterMap.VIRTUAL_KEYBOARD, code,
                KeyEvent.FLAG_FROM_SYSTEM, InputDevice.SOURCE_KEYBOARD,
            )
            inject.invoke(manager, event, 0)
        }
    }
}
