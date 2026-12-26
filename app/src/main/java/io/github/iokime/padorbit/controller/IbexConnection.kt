@file:Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
@file:android.annotation.SuppressLint("MissingPermission")

package io.github.iokime.padorbit.controller

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.content.Context
import io.github.iokime.padorbit.R
import kotlinx.coroutines.channels.Channel
import java.io.Closeable
import java.util.UUID

/** One connection per session. Only CCCDs are written, never Valve feature commands. */
internal class IbexConnection : BluetoothGattCallback(), Closeable {
    private val serviceId = UUID.fromString("100f6c32-1735-4313-b402-38567131e5f3")
    private val cccd = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    private val inputs = (0x75..0x7a).map {
        UUID.fromString("100f6c" + it.toString(16) + "-1735-4313-b402-38567131e5f3")
    }.toSet()
    private val pending = ArrayDeque<BluetoothGattCharacteristic>()
    private var gatt: BluetoothGatt? = null
    private var waitingMtu = false
    private var subscriptions = 0
    private var reportId: UUID? = null
    val reports = Channel<Ibex>(capacity = 12)

    @Synchronized
    fun open(context: Context, device: BluetoothDevice) {
        gatt = device.connectGatt(context, false, this, BluetoothDevice.TRANSPORT_LE)
            ?: throw PadError(R.string.pad_ble_error)
    }

    private inline fun safely(g: BluetoothGatt, operation: () -> Unit) {
        if (gatt !== g) return
        try {
            operation()
        } catch (_: Exception) {
            fail()
        }
    }

    private fun fail(message: Int = R.string.pad_ble_error) {
        reports.close(PadError(message))
    }

    @Synchronized
    override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) = safely(g) {
        if (status != 0 || newState == BluetoothProfile.STATE_DISCONNECTED) {
            fail()
        } else if (newState == BluetoothProfile.STATE_CONNECTED) {
            g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
            waitingMtu = g.requestMtu(100)
            if (!waitingMtu && !g.discoverServices()) fail()
        }
    }

    @Synchronized
    override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) = safely(g) {
        if (waitingMtu) {
            waitingMtu = false
            if (!g.discoverServices()) fail()
        }
    }

    @Synchronized
    override fun onServicesDiscovered(g: BluetoothGatt, status: Int) = safely(g) {
        if (status != 0) return@safely fail()
        val valve = g.getService(serviceId) ?: return@safely fail(R.string.pad_no_valve)
        pending.addAll(valve.characteristics.filter {
            it.uuid in inputs && it.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY != 0
        })
        subscribe(g)
    }

    private fun subscribe(g: BluetoothGatt) {
        // Android only allows one outstanding descriptor write at a time.
        while (pending.isNotEmpty()) {
            val ch = pending.removeFirst()
            val descriptor = ch.getDescriptor(cccd) ?: continue
            if (!g.setCharacteristicNotification(ch, true)) continue
            descriptor.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            if (g.writeDescriptor(descriptor)) return
        }
        if (subscriptions == 0) fail(R.string.pad_no_data)
    }

    @Synchronized
    override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) = safely(g) {
        if (status == 0) subscriptions++
        subscribe(g)
    }

    // Android 13+ calls this overload with a stable copy. Older versions only have ch.value.
    override fun onCharacteristicChanged(g: BluetoothGatt, ch: BluetoothGattCharacteristic, value: ByteArray) {
        accept(g, ch.uuid, value)
    }

    override fun onCharacteristicChanged(g: BluetoothGatt, ch: BluetoothGattCharacteristic) {
        ch.value?.let { accept(g, ch.uuid, it) }
    }

    @Synchronized
    private fun accept(g: BluetoothGatt, id: UUID, bytes: ByteArray) {
        if (gatt !== g || id !in inputs || (reportId != null && id != reportId)) return
        val input = Ibex.parse(bytes) ?: return
        reportId = id
        // Discard stale frames if Android stalls, but keep the latest complete state (incl. releases).
        if (reports.trySend(input).isFailure) {
            reports.tryReceive()
            reports.trySend(input)
        }
    }

    override fun close() {
        val old = synchronized(this) { gatt.also { gatt = null } }
        reports.cancel()
        runCatching { old?.disconnect() }
        runCatching { old?.close() }
    }
}
