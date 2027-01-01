package io.github.muserooms.notice.iphone

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Handler
import java.util.UUID

/**
 * [AncsPhone] over Android's Bluetooth. Decides nothing: it turns calls into GATT operations, and the callbacks, which
 * come on Bluetooth's own threads, into [AncsEvents] on [main].
 */
@SuppressLint("MissingPermission")
internal class AncsBluetooth(private val context: Context, private val main: Handler) {
    /** The phone at [address], or null when there is no Bluetooth or it is no address. */
    fun phone(address: String): AncsPhone? {
        val device = try { BluetoothAdapter.getDefaultAdapter()?.getRemoteDevice(address) } catch (_: Exception) { null } ?: return null
        return AncsPhone { overLe, whenSeen, events ->
            val callback = Callback(events)
            val g: BluetoothGatt? = device.connectGatt(context.applicationContext, whenSeen, callback,
                if (overLe) BluetoothDevice.TRANSPORT_LE else BluetoothDevice.TRANSPORT_BREDR)
            g?.let(::Gatt)?.also { callback.gatt = it }
        }
    }

    private class Gatt(private val g: BluetoothGatt) : AncsGatt {
        override fun requestMtu(mtu: Int) = g.requestMtu(mtu)
        override fun discoverServices() = g.discoverServices()

        /** BluetoothGatt.refresh, hidden in the SDK. */
        override fun refresh(): Boolean =
            runCatching { g.javaClass.getMethod("refresh").invoke(g) as Boolean }.getOrDefault(false)

        override fun subscriptions(): List<AncsGatt.Subscription>? {
            val service = g.getService(SERVICE) ?: return null
            // With one of them missing the table is not whole yet, and no notice would ever come.
            return listOf(DATA_SOURCE, NOTIFICATION_SOURCE).map { uuid ->
                service.getCharacteristic(uuid)?.getDescriptor(CCCD)?.let(::subscription) ?: return null
            }
        }

        fun subscription(d: BluetoothGattDescriptor) = AncsGatt.Subscription {
            g.setCharacteristicNotification(d.characteristic, true)
            d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
            g.writeDescriptor(d)
        }

        override fun controlPoint(): AncsGatt.ControlPoint? {
            val cp = g.getService(SERVICE)?.getCharacteristic(CONTROL_POINT) ?: return null
            return AncsGatt.ControlPoint { command -> cp.value = command; g.writeCharacteristic(cp) }
        }

        override fun close() { g.disconnect(); g.close() }
    }

    private inner class Callback(private val events: AncsEvents) : BluetoothGattCallback() {
        /**
         * Set on [main] as soon as connectGatt returns, and read only in steps posted there: a callback that is quicker
         * than that waits its turn.
         */
        lateinit var gatt: Gatt

        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            main.post { events.onConnection(gatt, newState == BluetoothProfile.STATE_CONNECTED, status) }
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            main.post { events.onMtu(gatt, mtu) }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            main.post { events.onServices(gatt) }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            main.post { events.onSubscribed(gatt, gatt.subscription(d), status) }
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            main.post { events.onCommandWritten(gatt) }
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            // Copied here: the next one is written over it.
            val v = c.value?.copyOf() ?: return
            main.post {
                when (c.uuid) {
                    NOTIFICATION_SOURCE -> events.onNotification(gatt, v)
                    DATA_SOURCE -> events.onData(gatt, v)
                }
            }
        }
    }

    private companion object {
        val SERVICE: UUID = UUID.fromString("7905F431-B5CE-4E99-A40F-4B1E122D00D0")
        val NOTIFICATION_SOURCE: UUID = UUID.fromString("9FBF120D-6301-42D9-8C58-25E699A21DBD")
        val CONTROL_POINT: UUID = UUID.fromString("69D1D8F3-45E1-49A8-9821-9BBDFDAAD9D9")
        val DATA_SOURCE: UUID = UUID.fromString("22EAC6E9-24D6-4BB5-BE44-B36ACE7C7BFB")
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
