package io.github.muserooms.notice.iphone

import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothProfile
import android.os.Handler
import android.os.Looper
import io.github.muserooms.phone.FakeBluetooth
import java.util.UUID
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** What comes from Android's Bluetooth, on its way to [AncsEvents]. The ids are Apple's. */
@RunWith(RobolectricTestRunner::class)
class AncsBluetoothTest {
    private val bluetooth = FakeBluetooth()
    private val ancs = AncsBluetooth(bluetooth.app, Handler(Looper.getMainLooper()))
    private val told = mutableListOf<String>()
    private val values = mutableListOf<ByteArray>()
    private val events = object : AncsEvents {
        override fun onConnection(g: AncsGatt, connected: Boolean, status: Int) { told += "connected $connected $status" }
        override fun onMtu(g: AncsGatt, mtu: Int) { told += "mtu $mtu" }
        override fun onServices(g: AncsGatt) { told += "services" }
        override fun onSubscribed(g: AncsGatt, subscription: AncsGatt.Subscription, status: Int) { told += "subscribed $status" }
        override fun onCommandWritten(g: AncsGatt) { told += "written" }
        override fun onNotification(g: AncsGatt, value: ByteArray) { told += "notification"; values += value }
        override fun onData(g: AncsGatt, value: ByteArray) { told += "data"; values += value }
    }
    private val notifications = UUID.fromString("9FBF120D-6301-42D9-8C58-25E699A21DBD")
    private val data = UUID.fromString("22EAC6E9-24D6-4BB5-BE44-B36ACE7C7BFB")
    private val control = UUID.fromString("69D1D8F3-45E1-49A8-9821-9BBDFDAAD9D9")

    private val gatt: AncsGatt = ancs.phone(ADDRESS)!!.connect(overLe = true, whenSeen = false, events)!!
    private val android: BluetoothGatt = shadowOf(bluetooth.device(ADDRESS)).bluetoothGatts.single()
    private val callback: BluetoothGattCallback get() = shadowOf(android).gattCallback

    private fun settle() = shadowOf(Looper.getMainLooper()).idle()

    private fun offer(vararg ids: UUID) {
        val service = BluetoothGattService(UUID.fromString("7905F431-B5CE-4E99-A40F-4B1E122D00D0"), BluetoothGattService.SERVICE_TYPE_PRIMARY)
        for (id in ids) service.addCharacteristic(BluetoothGattCharacteristic(id, BluetoothGattCharacteristic.PROPERTY_NOTIFY, 0).apply {
            addDescriptor(BluetoothGattDescriptor(UUID.fromString("00002902-0000-1000-8000-00805f9b34fb"), 0))
        })
        shadowOf(android).addDiscoverableService(service)
        android.discoverServices()
        settle()
    }

    @Test
    fun `what is no address is no phone`() = assertNull(ancs.phone("nonsense"))

    /** The callbacks come on Bluetooth's threads. */
    @Test
    fun `what happens is told on the main thread, not at once`() {
        settle(); told.clear()
        callback.onConnectionStateChange(android, 0, BluetoothProfile.STATE_CONNECTED)
        callback.onMtuChanged(android, 185, 0)
        callback.onConnectionStateChange(android, 19, BluetoothProfile.STATE_DISCONNECTED)
        assertTrue(told.isEmpty())
        settle()
        assertEquals(listOf("connected true 0", "mtu 185", "connected false 19"), told)
    }

    @Test
    fun `it can subscribe only once both sources are there`() {
        assertNull(gatt.subscriptions())
        assertNull(gatt.controlPoint())
        offer(notifications)
        assertNull("no notice would ever come", gatt.subscriptions())
    }

    @Test
    fun `with all there it subscribes and has a way to ask`() {
        offer(data, notifications, control)
        assertEquals(2, gatt.subscriptions()?.size)
        assertNotNull(gatt.controlPoint())
    }

    /** Android writes the next value over the last one. */
    @Test
    fun `each value is kept as it came`() {
        fun source(id: UUID) = BluetoothGattCharacteristic(id, 0, 0)
        val same = source(data)
        settle(); told.clear()
        same.value = byteArrayOf(1); callback.onCharacteristicChanged(android, same)
        same.value = byteArrayOf(2); callback.onCharacteristicChanged(android, same)
        callback.onCharacteristicChanged(android, source(notifications).apply { value = byteArrayOf(3) })
        callback.onCharacteristicChanged(android, source(UUID.randomUUID()).apply { value = byteArrayOf(4) })
        settle()
        assertEquals(listOf("data", "data", "notification"), told)
        assertArrayEquals(byteArrayOf(1, 2, 3), values.map { it.single() }.toByteArray())
    }

    @Test
    fun `closed, it lets go of Bluetooth`() {
        gatt.close()
        assertTrue(shadowOf(android).isClosed)
    }

    private companion object { const val ADDRESS = "AA:BB:CC:DD:EE:01" }
}
