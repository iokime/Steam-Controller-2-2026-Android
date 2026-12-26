package io.github.iokime.padorbit.controller

import java.net.InetAddress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class PadAutomationTest {
    private val connect = AdbEndpoint.CONNECT
    private val pairing = AdbEndpoint.PAIR
    private val here = InetAddress.getByName("192.0.2.1")
    private val other = InetAddress.getByName("192.0.2.2")
    private val pad = "01:23:45:67:89:AB"
    private val enabled = AutoTarget(pad, paired = true, paused = false)

    @Test fun connectionAndPairingHaveSeparateServiceTypes() {
        assertTrue(connect.matches("_adb-tls-connect._tcp."))
        assertTrue(pairing.matches("._adb-tls-pairing._tcp"))
        assertFalse(connect.matches(pairing.type))
        assertFalse(pairing.matches(connect.type))
        assertFalse(connect.matches("_adb._tcp"))
        assertFalse(connect.matches(null))
    }

    @Test fun ignoresOtherAndroidDevicesOnTheNetwork() {
        assertNull(connect.localPort(connect.type, 45001, listOf(other)) { it == here })
        assertNull(connect.localPort(pairing.type, 45001, listOf(here)) { it == here })
        assertEquals(45002, connect.localPort(connect.type, 45002, listOf(other, here)) { it == here })
    }

    @Test fun rejectsWildcardLoopbackMulticastAndBadPorts() {
        listOf("127.0.0.1", "0.0.0.0", "224.0.0.251", "::1", "::", "ff02::fb").forEach { ip ->
            assertNull(connect.localPort(connect.type, 45678, listOf(InetAddress.getByName(ip))) { true })
        }
        listOf(-1, 0, 80, 1023, 65536).forEach { port ->
            assertNull(connect.localPort(connect.type, port, listOf(here)) { true })
        }
    }

    @Test fun matchesOwnIpv6Address() {
        val ip = InetAddress.getByName("2001:db8::5")
        assertEquals(34000, pairing.localPort(pairing.type, 34000, listOf(ip)) { it == ip })
    }

    @Test fun discoveryOverridesStalePortOnNextConnection() = runTest {
        assertEquals(40002, connect.port(null, 40001) {
            assertEquals(connect, it)
            40002
        })
    }

    @Test fun fallbackUsesOnlyAValidPreviousConnectionPort() = runTest {
        assertEquals(40001, connect.port(null, 40001) { null })
        assertNull(connect.port(null, 0) { null })
        assertNull(connect.port(null, null) { null })
        assertNull(pairing.port(null, 40001) { null })
    }

    @Test fun explicitPortSkipsDiscovery() = runTest {
        for (endpoint in AdbEndpoint.entries) {
            assertEquals(40101, endpoint.port(40101, 40102) { error("Unexpected discovery") })
            assertNull(endpoint.port(0, 40102) { error("Invalid manual port") })
        }
    }

    @Test fun cancellationMustNotTryCachedPort() = runTest {
        try {
            connect.port(null, 49001) { throw CancellationException() }
            fail("Cancellation ignored")
        } catch (_: CancellationException) {
            // Expected on disconnect/stop.
        }
    }

    @Test fun startOnlyForOptedInDeviceAndPairedProfile() {
        assertTrue(enabled.canStart(pad, true, false, true))
        assertFalse(enabled.canStart("00:11:22:33:44:55", true, false, true))
        assertFalse(enabled.copy(address = null).canStart(null, true, false, true))
        assertFalse(enabled.copy(paired = false).canStart(pad, true, false, true))
        assertFalse(enabled.canStart(pad, false, false, true))
    }

    @Test fun duplicateConnectDoesNotInterruptRunningTestOrGame() {
        assertFalse(enabled.canStart(pad, true, true, true))
        assertFalse(enabled.canStart(pad, true, true, false))
    }

    @Test fun stopPersistsUntilNextRealBluetoothConnection() {
        val paused = enabled.copy(paused = true)
        assertFalse(paused.canStart(pad, true, false, false))
        assertTrue(paused.canStart(pad, true, false, true))
        assertTrue(enabled.canStart(pad, true, false, false))
    }
}
