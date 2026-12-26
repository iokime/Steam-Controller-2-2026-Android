package io.github.iokime.padorbit.controller

import kotlin.math.hypot
import kotlin.math.roundToInt

internal enum class AxisGroup { LEFT, RIGHT, LT, RT }

internal data class Zone(val inner: Int = 0, val outer: Int = 0, val boost: Int = 0) {
    init { require(inner in 0..40 && outer in 0..25 && boost in 0..35) }

    fun output(radius: Double): Double {
        val zero = inner / 100.0
        if (radius <= zero) return 0.0
        if (radius >= 1.0 - outer / 100.0) return 1.0
        val unit = (radius - zero) / (1.0 - outer / 100.0 - zero)
        return (boost + (100 - boost) * unit) / 100.0
    }

    // Preserve the stick's direction and the original corner range beyond the unit circle.
    fun stick(x: Int, y: Int): Pair<Int, Int> {
        val radius = hypot(x.toDouble(), y.toDouble()) / 32767.0
        if (radius >= 1.0 || radius == 0.0) return x to y
        val factor = output(radius) / radius
        return (x * factor).roundToInt() to (y * factor).roundToInt()
    }

    fun trigger(value: Int) = (255 * output(value / 255.0)).roundToInt()
}

internal data class Calibration(private val zones: Map<AxisGroup, Zone> = emptyMap()) {
    operator fun get(group: AxisGroup): Zone = zones[group] ?: NEUTRAL
    fun with(group: AxisGroup, value: Zone) =
        Calibration(if (value == NEUTRAL) zones - group else zones + (group to value))

    fun applyTo(raw: Ibex): Ibex {
        if (zones.isEmpty()) return raw
        val left = zones[AxisGroup.LEFT]?.stick(raw.lx, raw.ly)
        val right = zones[AxisGroup.RIGHT]?.stick(raw.rx, raw.ry)
        return raw.copy(
            lx = left?.first ?: raw.lx, ly = left?.second ?: raw.ly,
            rx = right?.first ?: raw.rx, ry = right?.second ?: raw.ry,
            lt = zones[AxisGroup.LT]?.trigger(raw.lt) ?: raw.lt,
            rt = zones[AxisGroup.RT]?.trigger(raw.rt) ?: raw.rt,
        )
    }

    companion object { private val NEUTRAL = Zone() }
}
