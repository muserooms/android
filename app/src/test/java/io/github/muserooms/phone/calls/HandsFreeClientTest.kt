package io.github.muserooms.phone.calls

import android.bluetooth.BluetoothDevice
import android.content.Intent
import android.os.Looper
import io.github.muserooms.phone.FakeBluetooth
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSystemClock

/** Calls through the phone, as Android's hands-free client gives them: hidden from apps, so all of it is found by name. */
@RunWith(RobolectricTestRunner::class)
class HandsFreeClientTest {
    class Call(private val state: Int, private val number: String, private val outgoing: Boolean = false) {
        fun getState() = state
        fun getNumber() = number
        fun isOutgoing() = outgoing
    }

    @Suppress("unused")
    internal class Client : FakeBluetooth.Profile() {
        @Volatile var now: List<Call> = emptyList()
        @Volatile var audio = 0
        val asked = CopyOnWriteArrayList<String>()
        /** Android does not do what it is asked. */
        @Volatile var broken = false
        fun getCurrentCalls(device: BluetoothDevice): List<Call> = if (broken) throw SecurityException("made up") else now
        fun getAudioState(device: BluetoothDevice): Int = audio
        fun acceptCall(device: BluetoothDevice, flag: Int): Boolean = asked.add("answer ${device.address}")
        fun rejectCall(device: BluetoothDevice): Boolean = asked.add("decline")
        fun terminateCall(device: BluetoothDevice, call: Call): Boolean = asked.add("end ${call.getNumber()}")
        fun dial(device: BluetoothDevice, number: String): Call? {
            asked += "dial $number"
            if (broken) throw SecurityException("made up")
            return Call(HandsFree.DIALING, number).takeIf { number.isNotEmpty() }
        }
        fun connectAudio(device: BluetoothDevice): Boolean = asked.add("here")
        fun disconnectAudio(device: BluetoothDevice): Boolean = asked.add("to the phone")
    }

    private val bluetooth = FakeBluetooth()
    private val client = bluetooth.profile(FakeBluetooth.CALLS, Client())
    private val phone = bluetooth.device("AA:BB:CC:DD:EE:01")
    private val seen = CopyOnWriteArrayList<HandsFreeState>()
    private var chosen: String? = phone.address.lowercase()
    /** How often it was asked which phone is the owner's: once for each thing done with the phone. */
    private val lookups = AtomicInteger()
    private val line = HandsFree(bluetooth.app, { lookups.incrementAndGet(); chosen }) { seen += it }

    private fun until(done: () -> Boolean) {
        val end = System.nanoTime() + 5_000_000_000L
        while (!done()) { check(System.nanoTime() < end) { "it did not happen: $seen ${client.asked}" }; Thread.sleep(5); shadowOf(Looper.getMainLooper()).idle() }
    }

    private fun connect() { client.up += phone; line.start(); until { line.connected } }
    private fun calls(vararg now: Call) {
        client.now = now.toList()
        bluetooth.app.sendBroadcast(Intent("android.bluetooth.headsetclient.profile.action.AG_CALL_CHANGED"))
    }

    @Test
    fun `a call that comes is shown with its number, and answered on that phone`() {
        connect()
        calls(Call(HandsFree.INCOMING, "0900000001"))
        until { line.ringing }
        assertTrue(seen.last().toString(), seen.last().number.isNotEmpty() && !seen.last().active)
        line.answer()
        until { client.asked.isNotEmpty() }
        assertEquals("answer ${phone.address}", client.asked.single())
    }

    /** Android ends one call for each request, whichever is named. */
    @Test
    fun `hanging up ends the call one is in, not the one that waits`() {
        connect()
        calls(Call(HandsFree.INCOMING, "0900000002"), Call(HandsFree.ACTIVE, "0900000001"))
        until { line.count == 2 }
        assertFalse("another one goes on", line.ringing)
        line.hangUp()
        until { client.asked.isNotEmpty() }
        assertEquals(listOf("end 0900000001"), client.asked.toList())
    }

    @Test
    fun `a call made here is told apart from one made on the phone`() {
        connect()
        calls(Call(HandsFree.DIALING, "0900000003", outgoing = true))
        until { line.inCall }
        assertFalse(seen.last().placedHere)
        calls()
        until { !line.inCall }
        line.dial("0900000004")
        until { "dial 0900000004" in client.asked }
        calls(Call(HandsFree.ALERTING, "0900000004", outgoing = true))
        until { line.inCall }
        assertTrue(seen.last().placedHere)
    }

    /** Nobody's phone is called from in its place. */
    @Test
    fun `another phone than the owner's is not used`() {
        chosen = "AA:BB:CC:DD:EE:99"
        client.up += phone
        client.now = listOf(Call(HandsFree.INCOMING, "0900000001"))
        line.start()
        until { lookups.get() == 1 }
        line.dial("0900000004")
        until { lookups.get() == 2 }
        chosen = null
        line.chosenChanged()
        until { line.ringing }
        assertTrue(client.asked.isEmpty())
    }

    @Test
    fun `the sound is moved to the phone and back`() {
        connect()
        line.moveToPhone()
        line.moveHere()
        line.decline()
        until { client.asked.size == 3 }
        assertEquals(listOf("to the phone", "here", "decline"), client.asked.toList())
    }

    @Test
    fun `a call the phone refused leaves no trace`() = leavesNoTrace { line.dial("") }

    @Test
    fun `a call Android could not make leaves no trace`() = leavesNoTrace { client.broken = true; line.dial("0900000004") }

    /** Otherwise the screen would take the next call, made on the phone, for one of its own. */
    private fun leavesNoTrace(dial: () -> Unit) {
        connect()
        dial()
        until { client.asked.size == 1 }
        client.broken = false
        calls(Call(HandsFree.DIALING, "0900000003", outgoing = true))
        until { line.inCall }
        assertFalse(seen.last().placedHere)
    }

    /** What was dialled went with the connection: what the phone does next is its own. */
    @Test
    fun `a call that was lost with the phone leaves no trace`() {
        connect()
        line.dial("0900000004")
        until { "dial 0900000004" in client.asked }
        client.up.clear()
        calls()
        until { !line.connected }
        client.up += phone
        calls(Call(HandsFree.DIALING, "0900000003", outgoing = true))
        until { line.inCall }
        assertFalse(seen.last().placedHere)
    }

    @Test
    fun `when the call cannot be read the screen does not keep the last one`() {
        connect()
        calls(Call(HandsFree.ACTIVE, "0900000001"))
        until { line.inCall }
        client.broken = true
        calls()
        until { !line.inCall }
        assertEquals(0, line.count)
        client.broken = false
        calls(Call(HandsFree.ACTIVE, "0900000001"))
        until { line.inCall }
    }

    @Test
    fun `a call put on hold and taken up again was never over`() {
        connect()
        calls(Call(HandsFree.ACTIVE, "0900000001"))
        until { line.inCall }
        calls(Call(HandsFree.HELD, "0900000001"))
        calls(Call(HandsFree.HELD, "0900000001"), Call(HandsFree.ACTIVE, "0900000002"))
        until { line.count == 2 }
        calls()
        until { !line.inCall }
        assertEquals("over once", 1, seen.dropWhile { !it.inCall }.count { !it.inCall })
    }

    @Test
    fun `the sound the owner sent to the phone stays there`() {
        connect()
        line.dial("0900000004")
        calls(Call(HandsFree.DIALING, "0900000004", outgoing = true))
        until { line.inCall }
        line.moveToPhone()
        until { "to the phone" in client.asked }
        ShadowSystemClock.advanceBy(Duration.ofSeconds(3))
        val before = lookups.get()
        line.chosenChanged()
        until { lookups.get() > before }
        Thread.sleep(50)
        assertEquals(listOf("dial 0900000004", "to the phone"), client.asked.toList())
    }

    @Test
    fun `the sound is asked for when the phone keeps it for two seconds`() {
        connect()
        line.dial("0900000004")
        until { client.asked.size == 1 }
        calls(Call(HandsFree.DIALING, "0900000004", outgoing = true))
        until { line.inCall }
        assertEquals(1, client.asked.size)
        ShadowSystemClock.advanceBy(Duration.ofSeconds(2))
        until { "here" in client.asked }
        assertEquals(listOf("dial 0900000004", "here"), client.asked.toList())
    }
}
