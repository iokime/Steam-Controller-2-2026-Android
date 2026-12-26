package io.github.iokime.padorbit.controller

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

internal data class TrackpadOptions(val enabled: Boolean = true, val speed: Int = 100) {
    companion object {
        const val MIN_SPEED = 25
        const val MAX_SPEED = 250
    }
}

internal enum class MouseStatus { OFF, STARTING, READY, FAILED }

/** Relative motion only. A new contact sets the origin, and lifting a finger clears fractions. */
internal class TrackpadMouse : ReportWriter(2) {
    companion object {
        const val NAME = "PadOrbit Trackpads"
        const val REGISTER = """{"id":2,"command":"register","name":"$NAME","vid":0,"pid":0,"bus":"usb","configuration":[{"type":100,"data":[1,2]},{"type":101,"data":[272,273]},{"type":102,"data":[0,1,8]}]}""" + "\n"
        private const val STEP = 128 * 100
        private const val SCROLL_STEP = 8000
    }

    private var last = Ibex()
    private var dx = 0
    private var dy = 0
    private var wheel = 0

    fun frame(input: Ibex, speed: Int = 100, resetMotion: Boolean = false): String {
        if (!resetMotion && last.pressed(Ibex.TOUCH_R) && input.pressed(Ibex.TOUCH_R)) {
            val scale = speed.coerceIn(TrackpadOptions.MIN_SPEED, TrackpadOptions.MAX_SPEED)
            dx += (input.cursorX - last.cursorX) * scale
            dy += (last.cursorY - input.cursorY) * scale
            if (dx / STEP != 0) emit(2, 0, dx / STEP)
            if (dy / STEP != 0) emit(2, 1, dy / STEP)
            dx %= STEP
            dy %= STEP
        } else {
            dx = 0
            dy = 0
        }
        if (!resetMotion && last.pressed(Ibex.TOUCH_L) && input.pressed(Ibex.TOUCH_L)) {
            wheel += input.scrollY - last.scrollY
            if (wheel / SCROLL_STEP != 0) emit(2, 8, wheel / SCROLL_STEP)
            wheel %= SCROLL_STEP
        } else wheel = 0
        click(input, Ibex.CLICK_R, 272) // BTN_LEFT
        click(input, Ibex.CLICK_L, 273) // BTN_RIGHT
        last = input
        return finish()
    }

    private fun click(input: Ibex, bit: Int, key: Int) {
        if (last.pressed(bit) != input.pressed(bit)) emit(1, key, if (input.pressed(bit)) 1 else 0)
    }
}

internal fun interface MouseConnection {
    suspend fun withMouse(ready: suspend (write: suspend (String) -> Unit) -> Unit)
}

/** The mouse can be removed or restarted without re-registering the Xbox controller. */
internal class TrackpadSession(private val options: StateFlow<TrackpadOptions>) {
    @Volatile var status = MouseStatus.OFF
        private set
    @Volatile private var sink: Channel<Ibex>? = null

    fun submit(input: Ibex) {
        val output = sink ?: return
        // Discard a stalled queue and reset the contact origin, retaining the current button state.
        if (output.trySend(input).isFailure) {
            while (output.tryReceive().isSuccess) { /* bounded queue */ }
            output.trySend(RESET)
            output.trySend(input)
        }
    }

    suspend fun run(connection: MouseConnection) {
        options.map { it.enabled }.distinctUntilChanged().collectLatest { enabled ->
            if (!enabled) {
                status = MouseStatus.OFF
                return@collectLatest
            }
            status = MouseStatus.STARTING
            try {
                connection.withMouse { write ->
                    val mouse = TrackpadMouse()
                    val reports = Channel<Ibex>(16)
                    sink = reports
                    status = MouseStatus.READY
                    try {
                        var reset = false
                        for (input in reports) {
                            if (input === RESET) {
                                reset = true
                                continue
                            }
                            val events = mouse.frame(input, options.value.speed, reset)
                            reset = false
                            if (events.isNotEmpty()) write(events)
                        }
                    } finally {
                        sink = null
                        reports.cancel()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                currentCoroutineContext().ensureActive()
                status = MouseStatus.FAILED
            }
        }
    }

    private companion object {
        val RESET = Ibex()
    }
}
