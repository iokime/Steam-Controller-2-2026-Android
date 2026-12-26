package io.github.iokime.padorbit.controller

import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TrackpadMouseTest {
    private val mouse = TrackpadMouse()
    private val right = 1 shl Ibex.TOUCH_R
    private val press = 1 shl Ibex.CLICK_R
    private val left = 1 shl Ibex.TOUCH_L
    private val menu = 1 shl Ibex.CLICK_L

    private fun events(json: String): List<List<Int>> {
        val record = Json.parseToJsonElement(json).jsonObject
        assertEquals(2, record.getValue("id").jsonPrimitive.int)
        val triplets = record.getValue("events").jsonArray.map { it.jsonPrimitive.int }.chunked(3)
        assertEquals(listOf(0, 0, 0), triplets.last())
        return triplets.dropLast(1)
    }

    @Test fun defaultMouseDeclaresRelativeAxesAndTwoButtons() {
        assertTrue(TrackpadOptions().enabled)
        val config = Json.parseToJsonElement(TrackpadMouse.REGISTER).jsonObject["configuration"]!!.jsonArray
        val entries = config.associate {
            it.jsonObject["type"]!!.jsonPrimitive.int to it.jsonObject["data"]!!.jsonArray.map { n -> n.jsonPrimitive.int }
        }
        assertEquals(listOf(1, 2), entries[100])
        assertEquals(listOf(272, 273), entries[101])
        assertEquals(listOf(0, 1, 8), entries[102])
        assertFalse(Uinput().register().contains(TrackpadMouse.NAME))
    }

    @Test fun rightContactUsesSignedRelativeMovementAndInvertsVerticalAxis() {
        val start = Ibex(right, cursorX = -1024, cursorY = -4096)
        assertEquals("", mouse.frame(start))
        val end = start.copy(cursorX = 1024, cursorY = -3840)
        assertEquals(listOf(listOf(2, 0, 16), listOf(2, 1, -2)), events(mouse.frame(end)))
        assertEquals("", mouse.frame(end))
        assertEquals(listOf(listOf(2, 0, -16), listOf(2, 1, 2)), events(mouse.frame(start)))
    }

    @Test fun bleToMouseMovement() {
        val bytes = ByteArray(45)
        bytes[3] = 0x20
        bytes[24] = -1
        assertEquals("", mouse.frame(Ibex.parse(bytes)!!))
        bytes[24] = 1
        bytes[26] = -1
        assertEquals(listOf(listOf(2, 0, 4), listOf(2, 1, 2)), events(mouse.frame(Ibex.parse(bytes)!!)))
    }

    @Test fun preservesSubpixelMotionButNotAcrossFingerLifts() {
        val touch = Ibex(right)
        mouse.frame(touch)
        assertEquals("", mouse.frame(touch.copy(cursorX = 127)))
        assertEquals("", mouse.frame(Ibex()))
        assertEquals("", mouse.frame(touch.copy(cursorX = -28000)))
        assertEquals("", mouse.frame(touch.copy(cursorX = -27999)))
        assertEquals(listOf(listOf(2, 0, 1)), events(mouse.frame(touch.copy(cursorX = -27872))))
        assertEquals("", mouse.frame(touch.copy(cursorX = 31000), resetMotion = true))
    }

    @Test fun pressDragAndReleaseWithNoRepeatedDown() {
        val drag = Ibex(right or press)
        assertEquals(listOf(listOf(1, 272, 1)), events(mouse.frame(drag)))
        assertEquals("", mouse.frame(drag))
        assertEquals(listOf(listOf(2, 0, 5)), events(mouse.frame(drag.copy(cursorX = 640))))
        assertEquals(listOf(listOf(1, 272, 0)), events(mouse.frame(Ibex())))
        assertEquals("", mouse.frame(Ibex()))
    }

    @Test fun speedChangesWithoutMovingOnItsOwn() {
        val touch = Ibex(right)
        mouse.frame(touch)
        assertEquals("", mouse.frame(touch, 250))
        assertEquals(listOf(listOf(2, 0, 10)), events(mouse.frame(touch.copy(cursorX = 512), 250)))
        assertEquals(listOf(listOf(2, 0, -1)), events(mouse.frame(touch, 25)))
    }

    @Test fun leftContactScrollsAndClicksIndependentlyOfRightContact() {
        val pad = Ibex(left, scrollX = 22222)
        mouse.frame(pad)
        assertEquals("", mouse.frame(pad.copy(scrollX = -12000)))
        val click = pad.copy(bits = left or menu or right, cursorX = 24000, scrollY = -16000)
        assertEquals(listOf(listOf(2, 8, -2), listOf(1, 273, 1)), events(mouse.frame(click)))
        assertEquals(listOf(listOf(2, 0, 1), listOf(1, 273, 0)),
            events(mouse.frame(click.copy(bits = right, cursorX = 24128))))
    }

    @Test fun disabledMouseNeverOpensAStreamAndSpeedDoesNotRestartIt() = runTest {
        val options = MutableStateFlow(TrackpadOptions(enabled = false))
        val session = TrackpadSession(options)
        val sent = mutableListOf<String>()
        var opened = 0
        var closed = 0
        val task = launch {
            session.run { ready ->
                opened++
                try {
                    ready { sent.add(it) }
                } finally {
                    closed++
                }
            }
        }
        runCurrent()
        assertEquals(0, opened)
        options.value = TrackpadOptions()
        runCurrent()
        assertEquals(MouseStatus.READY, session.status)
        session.submit(Ibex(right))
        runCurrent()
        options.value = TrackpadOptions(speed = 200)
        session.submit(Ibex(right, cursorX = 128))
        runCurrent()
        assertEquals(listOf(listOf(2, 0, 2)), events(sent.single()))
        assertEquals(1, opened)
        options.value = TrackpadOptions(enabled = false)
        runCurrent()
        assertEquals(MouseStatus.OFF, session.status)
        assertEquals(1, closed)
        options.value = TrackpadOptions()
        runCurrent()
        session.submit(Ibex(right, cursorX = -22000))
        runCurrent()
        assertEquals(1, sent.size)
        task.cancelAndJoin()
        assertEquals(2, closed)
    }

    @Test fun mouseFailureDoesNotCancelGamepadAndAllowsRetry() = runTest {
        val options = MutableStateFlow(TrackpadOptions())
        val session = TrackpadSession(options)
        var attempt = 0
        val task = launch {
            session.run { ready ->
                if (++attempt == 1) throw IOException("Registration failed")
                ready { throw IOException("Mouse disconnected") }
            }
        }
        runCurrent()
        assertEquals(MouseStatus.FAILED, session.status)
        assertTrue(task.isActive)
        options.value = TrackpadOptions(enabled = false)
        runCurrent()
        options.value = TrackpadOptions()
        runCurrent()
        assertEquals(MouseStatus.READY, session.status)
        session.submit(Ibex(press))
        runCurrent()
        assertEquals(MouseStatus.FAILED, session.status)
        assertTrue(task.isActive)
        assertTrue(Uinput().frame(Ibex(1), emptyMap()).contains("1,304,1"))
        task.cancelAndJoin()
    }
}
