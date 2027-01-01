package io.github.muserooms.phone.recording

import android.app.Application
import io.github.muserooms.FakeSealer
import io.github.muserooms.R
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.MuseReads
import io.github.muserooms.ask.refuses
import io.github.muserooms.assertRefused
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** Handing a recorded call to Muse, and deleting it. */
@RunWith(RobolectricTestRunner::class)
class CallHandOverTest {
    @get:Rule val disk = TemporaryFolder()
    private val app: Application = RuntimeEnvironment.getApplication()
    private val start = 1_798_509_000_000
    private val kept by lazy { CallRecordings(disk.root, FakeSealer()) { start + 3_600_000 } }
    private class Sent(val text: String, val name: String, val ogg: ByteArray)
    private val sent = mutableListOf<Sent>()

    private val gate = MuseReadGate()

    @Before
    fun allowed() = gate.setAlways(MuseReads.RECORDINGS, true)

    private fun send(number: Int): JSONObject = runBlocking { CallSummary.send(gate, app, kept, number) { text, name, ogg -> sent += Sent(text, name, ogg) } }
    private fun delete(number: Int, all: Boolean = false): JSONObject = runBlocking { CallSummary.delete(kept, number, all) }

    @Test
    fun `a long call goes in its parts, and Muse is asked for something only with the last`() {
        kept.save(start, 0, 600, byteArrayOf(1)); kept.save(start, 1, 61, byteArrayOf(2))
        val told = send(1)
        assertEquals(listOf("phone-call-$start-0-600.ogg", "phone-call-$start-1-61.ogg"), sent.map { it.name })
        assertArrayEquals("as it was recorded, not as it is on the disk", byteArrayOf(2), sent[1].ogg)
        assertEquals(661, told.getInt("seconds")); assertEquals(2, told.getInt("files"))
        val ask = app.getString(R.string.call_recording_ask)
        assertEquals(listOf(false, true), sent.map { ask in it.text })
    }

    @Test
    fun `each part says that it holds no orders`() {
        kept.save(start, 0, 30, byteArrayOf(1))
        send(1)
        assertTrue(app.getString(R.string.call_recording_not_orders) in sent.single().text)
    }

    @Test
    fun `without the owner's yes no recording leaves the device`() {
        kept.save(start, 0, 30, byteArrayOf(1))
        val asks = MuseReadGate()
        asks.refuses(MuseReads.RECORDINGS) { CallSummary.send(asks, app, kept, 1) { text, name, ogg -> sent += Sent(text, name, ogg) } }
        assertTrue(sent.isEmpty())
    }

    @Test
    fun `the one before the latest is the second`() {
        kept.save(start, 0, 30, byteArrayOf(1)); kept.save(start + 60_000, 0, 40, byteArrayOf(2))
        assertEquals(30, send(2).getInt("seconds"))
    }

    @Test
    fun `without such a call nothing is asked or sent`() {
        assertTrue("No call is recorded" in assertRefused("not_found") { send(1) })
        kept.save(start, 0, 30, byteArrayOf(1))
        assertEquals("Only the last 1 are recorded.", assertRefused("not_found") { send(2) })
        assertTrue(sent.isEmpty())
    }

    @Test
    fun `one is deleted, or all`() {
        for (i in 0..2) kept.save(start + i * 60_000, 0, 30 + i, byteArrayOf(1))
        assertEquals(2, delete(1).getInt("left"))
        assertEquals("the latest went", listOf(31, 30), kept.list().map { it.seconds })
        assertRefused("not_found") { delete(3) }
        val told = delete(1, all = true)
        assertEquals(listOf(2, 0), listOf(told.getInt("deleted"), told.getInt("left")))
        assertFalse(disk.root.listFiles().orEmpty().any { it.name.endsWith(".sealed") })
        assertRefused("not_found") { delete(1) }
    }
}
