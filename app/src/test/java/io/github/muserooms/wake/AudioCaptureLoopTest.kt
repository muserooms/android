package io.github.muserooms.wake

import io.github.muserooms.audio.MicLoan
import io.github.muserooms.audio.WakeCallGuard
import io.github.muserooms.muse.wakeword.PreRollFrameBuffer
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.voice.WakeEar
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Who has the microphone, and that it always comes back. */
@RunWith(RobolectricTestRunner::class)
class AudioCaptureLoopTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val state = MutableStateFlow(MuseRoomsUiState(isPaired = true, hasSdkToken = true, hasMicPermission = true))
    private val loan = MicLoan()
    private val open = AtomicInteger()
    private val most = AtomicInteger()
    private val opened = AtomicInteger()
    private val earsOpen = AtomicInteger()
    private val frames = AtomicInteger()
    private val waits = CopyOnWriteArrayList<Long>()
    /** Goes wrong at the next chance. */
    @Volatile private var openFails = false
    @Volatile private var readFails = false
    @Volatile private var cameBack = false

    private inner class Mic : OpenMic {
        init {
            if (openFails) { openFails = false; throw IOException("in use") }
            opened.incrementAndGet()
            most.accumulateAndGet(open.incrementAndGet(), ::maxOf)
        }
        override suspend fun nextFrame(): ByteArray {
            delay(1)
            if (readFails) { readFails = false; throw IOException("gone") }
            frames.incrementAndGet()
            return ByteArray(1_920) { (it % 7).toByte() }
        }
        override fun close() { open.decrementAndGet() }
    }

    private inner class Ear : WakeEar {
        init { earsOpen.incrementAndGet() }
        override fun reset() = Unit
        override fun feed(pcm24k: ShortArray, frames: Int) = false
        override fun takePeakScore() = 0f
        override fun close() { earsOpen.decrementAndGet() }
    }

    private val room = object : Hearing.Room {
        override val word = WakeWords.State()
        override val callActive = false
        override val block: String? = null
        override fun micTaken() = false
        override fun micCameBack() = cameBack.also { cameBack = false }
        override fun woke(generation: Long) = Unit
        override fun wokeAlone() = Unit
        override fun frameForCall() = Unit
        override fun overflow() = Unit
        override fun heard(pcm: ByteArray?) = Unit
        override fun repairWord() = Unit
    }
    private val loop = AudioCaptureLoop(loan, scope, state, PreRollFrameBuffer(), WakeCallGuard(), { Mic() }, { Ear() }, room) { waits += it; delay(1) }

    @After
    fun done() = scope.cancel()

    private fun until(what: String, so: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000L
        while (!so()) { assertTrue(what, System.nanoTime() < end); Thread.sleep(2) }
    }
    private fun listening() { loop.ensureAudioLoop(); until("it listens") { state.value.wakeListeningActive && frames.get() > 2 } }

    @Test
    fun `it listens, once however often it is asked`() {
        repeat(5) { loop.ensureAudioLoop() }
        listening()
        assertEquals(1, opened.get())
    }

    /** The sound of a phone call stays silent while anyone else listens. */
    @Test
    fun `a phone call gets the microphone closed, and it opens again after`() {
        listening()
        loan.take(waitMs = 5_000)
        assertEquals("closed before the call has it", 0, open.get())
        until("the screen knows") { !state.value.wakeListeningActive }
        until("it asks again now and then") { waits.count { it == 100L } > 3 }
        assertEquals(1, opened.get())
        loan.giveBack()
        until("it listens again") { open.get() == 1 && state.value.wakeListeningActive }
    }

    @Test
    fun `a microphone that breaks off is opened again after a moment`() {
        listening()
        readFails = true
        until("opened anew") { opened.get() == 2 && state.value.wakeListeningActive }
        assertEquals(listOf(1_500L), waits)
        assertEquals("nothing is left open", 1 to 1, open.get() to earsOpen.get())
    }

    /** A call must not wait for a microphone that never opened. */
    @Test
    fun `one that cannot be opened leaves nothing behind`() {
        openFails = true
        listening()
        assertEquals(listOf(1_500L), waits)
        assertEquals(1, earsOpen.get())
    }

    @Test
    fun `back from another app it is opened anew at once`() {
        listening()
        cameBack = true
        until("opened anew") { opened.get() == 2 && state.value.wakeListeningActive }
        assertTrue(waits.isEmpty())
    }

    @Test
    fun `without the permission it stays closed until there is one`() {
        state.value = state.value.copy(hasMicPermission = false)
        loop.ensureAudioLoop()
        until("it looks again") { waits.count { it == 2_000L } > 2 }
        assertEquals(0, opened.get())
        state.value = state.value.copy(hasMicPermission = true)
        until("it listens") { open.get() == 1 }
        state.value = state.value.copy(hasMicPermission = false)
        until("taken away, it closes") { open.get() == 0 }
        until("the screen knows") { !state.value.wakeListeningActive }
    }

    @Test
    fun `started anew it never has the microphone twice`() {
        listening()
        // Often, as it depends on when each begins: one that is replaced before it began must not leave the one before it going.
        repeat(100) {
            repeat(5) { loop.restartAudioLoop() }
            val before = frames.get()
            until("it listens, round $it") { open.get() == 1 && frames.get() > before + 2 }
        }
        assertEquals(1, most.get())
    }

    @Test
    fun `it closes with the app`() {
        listening()
        scope.cancel()
        until("closed") { open.get() == 0 && earsOpen.get() == 0 }
        assertTrue("free for others", loan.hold())
        assertFalse(loan.wanted)
    }
}
