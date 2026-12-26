package io.github.iokime.padorbit.controller

import org.junit.Assert.*
import org.junit.Test

class CalibrationTest {
    @Test fun defaultsAreExactIdentity() {
        val raw = Ibex(bits = 123, lt = 155, rt = 5, lx = -32767, ry = 32767, cursorX = 512)
        assertSame(raw, Calibration().applyTo(raw))
    }

    @Test fun centerDriftIsRejectedRadially() {
        val zone = Zone(inner = 10)
        assertEquals(0 to 0, zone.stick(2000, -2000))
        val diagonal = zone.stick(3000, -3000)
        assertTrue(diagonal.first > 0)
        assertEquals(-diagonal.second, diagonal.first)
    }

    @Test fun antiDeadZoneNeverMovesAnIdleStick() {
        val z = Zone(inner = 10, boost = 20)
        assertEquals(0.0, z.output(0.0), 0.0)
        assertEquals(0.0, z.output(.10), 0.0)
        assertTrue(z.output(.1001) > .20)
        assertEquals(0 to 0, z.stick(0,0))
    }

    @Test fun outerEdgeAndTriggerUseFullRange() {
        val z = Zone(10, 15, 5)
        assertEquals(-32767 to 0, z.stick(-30000, 0))
        assertEquals(255, z.trigger(220))
        assertEquals(0, z.trigger(22))
    }

    @Test fun allFourChannelsAreIndependentAndRawIsUnchanged() {
        val raw = Ibex(bits = 55, lx = 800, rx = 800, lt = 31, rt = 31, cursorX = 2000, scrollY = -7)
        val tuned = Calibration().with(AxisGroup.LEFT, Zone(15)).with(AxisGroup.RT, Zone(15))
        assertEquals(raw.copy(lx = 0, rt = 0), tuned.applyTo(raw))
        assertEquals(raw, tuned.with(AxisGroup.LEFT, Zone()).with(AxisGroup.RT, Zone()).applyTo(raw))
    }

    @Test fun acrossAllPositionsOutputIsMonotonicAndBounded() {
        for (z in listOf(Zone(40,25,35), Zone(0,20,10), Zone(15,0,0))) {
            var last = 0
            for (i in 0..32767) {
                val v = z.stick(i,0).first
                assertTrue(v in last..32767)
                last = v
            }
            assertEquals(32767, last)
        }
    }

    @Test fun anglePreservedAndCornersNotClipped() {
        val z = Zone(12, 14, 18)
        val p = z.stick(8000, -16000)
        assertEquals(p.first * -2.0, p.second.toDouble(), 1.0)
        assertEquals(32767 to -32767, z.stick(32767, -32767))
    }

    @Test fun fullTriggerAndPhysicalButtonsPreservedAfterCalibration() {
        val tuning = Calibration().with(AxisGroup.LT, Zone(40))
        val input = Ibex(bits = 1 shl Xbox.LT.bit, lt = 10)
        assertTrue(Uinput().frame(tuning.applyTo(input), emptyMap()).contains("3,2,255"))
    }
}
