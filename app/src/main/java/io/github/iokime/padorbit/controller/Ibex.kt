package io.github.iokime.padorbit.controller

// Valve Ibex GATT notifications omit the USB report ID.
internal data class Ibex(
    val bits: Int = 0,
    val lt: Int = 0, val rt: Int = 0,
    val lx: Int = 0, val ly: Int = 0, val rx: Int = 0, val ry: Int = 0,
    val scrollY: Int = 0, val cursorX: Int = 0, val cursorY: Int = 0,
    val scrollX: Int = 0,
) {
    fun pressed(bit: Int) = bits and (1 shl bit) != 0
    fun pressed(button: Xbox) = pressed(button.bit)

    companion object {
        const val QUICK_ACCESS = 4
        const val STICK_TOUCH_R = 20
        const val TOUCH_R = 21
        const val CLICK_R = 22
        const val STICK_TOUCH_L = 24
        const val TOUCH_L = 25
        const val CLICK_L = 26
        const val GRIP_R = 28
        const val GRIP_L = 29

        fun parse(bytes: ByteArray): Ibex? {
            // Short status, battery and acknowledgement packets carry no input.
            if (bytes.size < 40) return null
            fun u16(i: Int) = (bytes[i].toInt() and 255) or ((bytes[i + 1].toInt() and 255) shl 8)
            fun signed(i: Int) = u16(i).toShort().toInt()
            fun trigger(i: Int) = u16(i).coerceAtMost(32767) * 255 / 32767
            // Sticks are positive up on Ibex and positive down on Android.
            fun stick(i: Int) = signed(i).coerceAtLeast(-32767)
            return Ibex(
                u16(1) or (u16(3) shl 16), trigger(5), trigger(7),
                stick(9), -stick(11), stick(13), -stick(15),
                scrollY = signed(19), cursorX = signed(23), cursorY = signed(25),
                scrollX = signed(17),
            )
        }
    }
}

internal enum class Paddle(val bit: Int) { L4(17), L5(18), R4(7), R5(8) }

internal enum class Xbox(val label: String, val bit: Int, val key: Int = 0) {
    A("A", 0, 304), B("B", 1, 305), X("X", 2, 307), Y("Y", 3, 308),
    LB("LB", 19, 310), RB("RB", 9, 311), LS("LS", 15, 317), RS("RS", 5, 318),
    VIEW("View", 14, 314), MENU("Menu", 6, 315), GUIDE("Xbox", 16, 316),
    UP("↑", 13), DOWN("↓", 10), LEFT("←", 12), RIGHT("→", 11),
    LT("LT", 27), RT("RT", 23),
}

internal typealias Bindings = Map<Paddle, Xbox>

internal fun Ibex.mapped(bindings: Bindings): Int {
    var result = bits
    // OR before diffing. Releasing a paddle must never release a held face button.
    for ((paddle, target) in bindings) {
        if (pressed(paddle.bit)) result = result or (1 shl target.bit)
    }
    return result
}
