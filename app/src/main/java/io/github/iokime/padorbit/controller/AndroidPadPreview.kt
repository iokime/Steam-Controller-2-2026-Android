package io.github.iokime.padorbit.controller

import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.Window
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Attached only while the controller tab is showing a registered virtual pad.
 * Do not turn a test press of B into Back, or A into a click on the Stop button.
 */
internal class AndroidPadPreview(private val id: Int) {
    var lastKey by mutableStateOf("—")
        private set
    var motions by mutableLongStateOf(0)
        private set

    // Intercept only this controller, before a focused button can consume A or B.
    // All other input (including mouse clicks) follows the normal window callback.
    fun listen(window: Window): () -> Unit {
        val original: Window.Callback = window.callback ?: return {}
        val listener = object : Window.Callback by original {
            override fun dispatchKeyEvent(event: KeyEvent): Boolean =
                onKey(event) || original.dispatchKeyEvent(event)

            override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean =
                onMotion(event) || original.dispatchGenericMotionEvent(event)
        }
        window.callback = listener
        return { if (window.callback === listener) window.callback = original }
    }

    private fun onKey(event: KeyEvent): Boolean {
        if (event.deviceId != id) return false
        if (event.action == KeyEvent.ACTION_DOWN) {
            lastKey = KeyEvent.keyCodeToString(event.keyCode).removePrefix("KEYCODE_")
        }
        return true
    }

    private fun onMotion(event: MotionEvent): Boolean {
        if (event.deviceId != id || !event.isFromSource(InputDevice.SOURCE_JOYSTICK)) return false
        motions++
        return true
    }
}
