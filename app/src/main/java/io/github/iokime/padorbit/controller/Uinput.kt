package io.github.iokime.padorbit.controller

/** Buffer a single Linux input report for a single virtual device. */
internal abstract class ReportWriter(private val id: Int) {
    private val output = StringBuilder(256)

    protected fun emit(type: Int, code: Int, value: Int) {
        if (output.isEmpty()) output.append("""{"id":$id,"command":"inject","events":[""")
        output.append(type).append(',').append(code).append(',').append(value).append(',')
    }

    protected fun finish(): String {
        if (output.isEmpty()) return ""
        output.append("0,0,0]}\n") // SYN_REPORT
        val report = output.toString()
        output.setLength(0)
        return report
    }
}

/** Numeric uinput codes work with both old and new Android JSON parsers. */
internal class Uinput : ReportWriter(1) {
    companion object {
        const val NAME = "Microsoft X-Box 360 pad"
        const val VID = 0x045e
        const val PID = 0x028e
        private val keys = Xbox.entries.filter { it.key != 0 }
        private val axes = intArrayOf(0, 1, 2, 3, 4, 5, 16, 17)
    }

    fun register(): String {
        val abs = axes.joinToString(",") { code ->
            val max = when (code) {
                2, 5 -> 255
                16, 17 -> 1
                else -> 32767
            }
            val min = if (max == 255) 0 else -max
            """{"code":$code,"info":{"value":0,"minimum":$min,"maximum":$max,"flat":0,"fuzz":0,"resolution":0}}"""
        }
        val padKeys = keys.joinToString(",") { it.key.toString() }
        val pad = """{"id":1,"command":"register","name":"$NAME","vid":$VID,"pid":$PID,"bus":"usb","configuration":[{"type":100,"data":[1,3]},{"type":101,"data":[$padKeys]},{"type":103,"data":[${axes.joinToString(",")}]}],"abs_info":[$abs]}"""
        return "$pad\n"
    }

    private var previousBits = 0
    private val values = IntArray(axes.size)

    private fun axis(index: Int, value: Int) {
        if (values[index] != value) {
            values[index] = value
            emit(3, axes[index], value)
        }
    }

    fun frame(input: Ibex, bindings: Bindings): String {
        val bits = input.mapped(bindings)
        fun down(button: Xbox) = (bits ushr button.bit) and 1
        val changes = bits xor previousBits
        for (button in keys) {
            if (changes and (1 shl button.bit) != 0) emit(1, button.key, down(button))
        }
        axis(0, input.lx)
        axis(1, input.ly)
        axis(2, if (down(Xbox.LT) == 1) 255 else input.lt)
        axis(3, input.rx)
        axis(4, input.ry)
        axis(5, if (down(Xbox.RT) == 1) 255 else input.rt)
        axis(6, down(Xbox.RIGHT) - down(Xbox.LEFT))
        axis(7, down(Xbox.DOWN) - down(Xbox.UP))
        previousBits = bits
        return finish()
    }
}
