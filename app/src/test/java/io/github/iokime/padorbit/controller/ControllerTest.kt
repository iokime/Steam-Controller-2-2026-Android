package io.github.iokime.padorbit.controller

import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class ControllerTest {
    private val pad = Uinput()
    private fun events(json: String) = Json.parseToJsonElement(json).jsonObject
        .getValue("events").jsonArray.map { it.jsonPrimitive.int }.chunked(3)
    private fun Ibex.send(map: Bindings = emptyMap()) = pad.frame(this, map)

    @Test fun ignoresStatusReports() {
        for (size in listOf(0, 5, 14, 29, 39)) assertNull(Ibex.parse(ByteArray(size)))
    }

    @Test fun bluetoothHasNoReportId() {
        val raw = ByteArray(45)
        raw[0] = -1 // sequence, not buttons
        raw[1] = 0x81.toByte()
        raw[2] = 1
        raw[3] = 6
        raw[4] = 0x20
        raw[5] = -1
        raw[6] = 127
        raw[8] = 64
        raw[10] = -128
        raw[11] = -1
        raw[12] = 127
        raw[14] = 1
        raw[16] = -128
        raw[17] = 45
        raw[18] = 1
        raw[20] = -1
        raw[23] = 20
        raw[25] = 12
        val parsed = Ibex.parse(raw)!!
        assertEquals(Ibex(0x20060181, 255, 127, -32767, -32767, 256, 32767, -256, 20, 12, 301), parsed)
        assertTrue(Paddle.entries.all { parsed.pressed(it.bit) })
    }

    @Test fun previewSensorsAreIndependentOfXboxButtons() {
        val raw = ByteArray(45)
        raw[1] = 0x10
        raw[3] = 0x70
        raw[4] = 0x37
        val input = Ibex.parse(raw)!!
        val sensors = listOf(Ibex.QUICK_ACCESS, Ibex.STICK_TOUCH_L, Ibex.STICK_TOUCH_R,
            Ibex.GRIP_L, Ibex.GRIP_R, Ibex.TOUCH_L, Ibex.TOUCH_R, Ibex.CLICK_L, Ibex.CLICK_R)
        assertEquals(9, sensors.toSet().size)
        assertTrue(sensors.all { input.pressed(it) })
        assertEquals("", input.send())
    }

    @Test fun createsXboxAxesWithLinuxRanges() {
        val reg = Json.parseToJsonElement(pad.register()).jsonObject
        assertEquals(0x045e, reg.getValue("vid").jsonPrimitive.int)
        assertEquals(0x028e, reg.getValue("pid").jsonPrimitive.int)
        val axes = reg.getValue("abs_info").jsonArray.associate { axis ->
            val info = axis.jsonObject.getValue("info").jsonObject
            axis.jsonObject.getValue("code").jsonPrimitive.int to
                (info.getValue("minimum").jsonPrimitive.int..info.getValue("maximum").jsonPrimitive.int)
        }
        assertEquals(setOf(0,1,2,3,4,5,16,17), axes.keys)
        assertEquals(-32767..32767, axes[3])
        assertEquals(0..255, axes[5])
        assertEquals(-1..1, axes[17])
    }

    @Test fun usesAndroidXboxKeyLayout() {
        val input = Ibex(bits = 0x9ffff)
        assertEquals(listOf(304,305,307,308,310,311,317,318,314,315,316),
            events(input.send()).filter { it.first() == 1 }.map { it[1] })
        assertEquals("", input.send())
        assertEquals(listOf(0,0,0), events(Ibex().send()).last())
    }

    @Test fun releasesOnlyWhenAllSourcesAreUp() {
        val map = mapOf(Paddle.L4 to Xbox.A, Paddle.R5 to Xbox.A)
        assertEquals(listOf(listOf(1,304,1), listOf(0,0,0)), events(Ibex(0x20000).send(map)))
        assertEquals("", Ibex(0x20101).send(map))
        assertEquals("", Ibex(0x100).send(map))
        assertEquals(listOf(1,304,0), events(Ibex().send(map)).first())
    }

    @Test fun changingMappingReleasesOldTarget() {
        val input = Ibex(0x80)
        assertEquals("", input.send())
        input.send(mapOf(Paddle.R4 to Xbox.X))
        assertEquals(listOf(listOf(1,307,0), listOf(1,308,1), listOf(0,0,0)),
            events(input.send(mapOf(Paddle.R4 to Xbox.Y))))
    }

    @Test fun triggerRestoresPhysicalPosition() {
        val map = mapOf(Paddle.L5 to Xbox.RT)
        assertEquals(listOf(3,5,255), events(Ibex(0x40000, rt = 90).send(map)).first())
        assertEquals(listOf(3,5,90), events(Ibex(rt = 90).send(map)).first())
    }

    @Test fun hatNeutralizesOppositesAndReportsDiagonals() {
        assertEquals(listOf(listOf(3,16,1), listOf(3,17,-1), listOf(0,0,0)), events(Ibex(0x2800).send()))
        assertEquals(listOf(listOf(3,16,0), listOf(3,17,0), listOf(0,0,0)), events(Ibex(0x3c00).send()))
    }

    @Test fun nativeTrackpadsAreUntouched() {
        assertFalse(pad.register().contains(TrackpadMouse.NAME))
        assertEquals("", Ibex(0x6600000, cursorX = 512).send())
        assertEquals("", Ibex(0x6600000, cursorX = 4096).send())
    }

    @Test fun extraMouseResetsAtFingerLiftAndUsesSeparateDevice() {
        val output = TrackpadMouse()
        assertEquals(1, pad.register().trim().lines().size)
        assertEquals(2, Json.parseToJsonElement(TrackpadMouse.REGISTER).jsonObject.getValue("id").jsonPrimitive.int)
        fun send(input: Ibex) = output.frame(input)
        val touch = Ibex(0x2200000, cursorX = 1024)
        assertEquals("", send(touch))
        val moved = send(touch.copy(cursorX = 1280, cursorY = -128, scrollY = 8000))
        assertEquals(2, Json.parseToJsonElement(moved).jsonObject.getValue("id").jsonPrimitive.int)
        assertEquals(listOf(listOf(2,0,2),listOf(2,1,1),listOf(2,8,1),listOf(0,0,0)), events(moved))
        assertEquals("", send(Ibex()))
        assertEquals("", send(touch.copy(cursorX = -12000)))
        val click = Ibex(0x4400001)
        assertEquals(listOf(1,304,1), events(click.send()).first())
        assertEquals(listOf(listOf(1,272,1),listOf(1,273,1),listOf(0,0,0)), events(send(click)))
    }

    @Test fun validatesPorts() {
        listOf("", "127.0.0.1:1234", "0", "999", "65536", "1234;").forEach { assertNull(it.asPort()) }
        assertEquals(37005, "37005".asPort())
    }
}
