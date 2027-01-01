package io.github.muserooms.phone.recording

import io.github.muserooms.FakeSealer
import io.github.muserooms.phone.sound.CallSound
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CallRecorderTest {
    @get:Rule val folder = TemporaryFolder()

    /** There is no encoder in a unit test, so the recorder meets a device that gives it none. */
    @Test fun `a recording that cannot start says so and never stops the call`() {
        val recordings = CallRecordings(folder.root, FakeSealer())
        val lost = CountDownLatch(1)
        val recorder = CallRecorder(recordings, {}) { lost.countDown() }
        assertTrue(lost.await(10, TimeUnit.SECONDS))
        assertTrue(recorder.broken)
        // The call goes on with its sound.
        repeat(1_000) { recorder.caller(ShortArray(256)); recorder.room(ShortArray(256)) }
        recorder.close()
        assertEquals(emptyList<CallRecordings.Recording>(), recordings.list())
    }

    /** A file with a letter for each second written. */
    @Volatile private var draftsFail = false
    private inner class Letters : CallRecorder.Part {
        private var samples = 0
        var ended = false
        var heard = 0
        override fun write(samples: ShortArray) { this.samples += samples.size; heard = maxOf(heard, samples.maxOf { it.toInt() }) }
        override fun soFar(): ByteArray { check(!draftsFail) { "no room" }; return whole() }
        private fun whole() = ByteArray(samples / CallSound.RATE) { 'a'.code.toByte() }
        override fun finish() = whole()
        override fun close() { ended = true }
    }
    private val made = java.util.Collections.synchronizedList(mutableListOf<Letters>())
    private var refuseAfter = Int.MAX_VALUE
    private val halfMinute = ShortArray(CallSound.RATE * 30)
    private fun recorder(kept: CallRecordings, onLost: () -> Unit = {}) =
        CallRecorder(kept, {}, { if (made.size >= refuseAfter) error("no encoder") else Letters().also { made += it } }, onLost)
    private fun files() = folder.root.list().orEmpty().map { it.substringAfter('-') }.sorted()
    private fun until(what: String, so: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000L
        while (!so()) { assertTrue(what, System.nanoTime() < end); Thread.sleep(5) }
    }

    @Test fun `a call is kept as far as it went, and whole at its end`() {
        val recordings = CallRecordings(folder.root, FakeSealer())
        val recorder = recorder(recordings)
        repeat(3) { recorder.room(halfMinute) }
        // A killed app would leave this much.
        until("a draft") { files() == listOf("0-90.draft") }
        recorder.room(ShortArray(CallSound.RATE * 4))
        recorder.close()
        until("the whole call") { files() == listOf("0-94.sealed") }
        val call = recordings.list().single()
        assertEquals(94, call.seconds)
        assertEquals(94, recordings.read(call.parts.single()).size)
        until("its memory is freed") { made.single().ended }
    }

    @Test fun `both sides of the call are on it`() {
        val recordings = CallRecordings(folder.root, FakeSealer())
        val recorder = recorder(recordings)
        repeat(20) { recorder.caller(ShortArray(256) { 900 }); recorder.room(ShortArray(256)) }
        until("the caller") { made.singleOrNull()?.let { it.heard > 300 } == true }
        recorder.close()
        until("its memory is freed") { made.single().ended }
    }

    /** A draft is only for an app that is killed. */
    @Test fun `without a draft the recording goes on`() {
        draftsFail = true
        val recordings = CallRecordings(folder.root, FakeSealer())
        val recorder = recorder(recordings)
        repeat(3) { recorder.room(halfMinute) }
        recorder.close()
        until("the whole call") { files() == listOf("0-90.sealed") }
        assertEquals(false, recorder.broken)
    }

    @Test fun `a long call is cut into parts that can be sent`() {
        val recordings = CallRecordings(folder.root, FakeSealer())
        val recorder = recorder(recordings)
        repeat(17) { recorder.room(halfMinute) }
        until("the second part") { "1-30.draft" in files() }
        recorder.close()
        until("both parts") { files() == listOf("0-480.sealed", "1-30.sealed") }
        assertEquals(510, recordings.list().single().seconds)
    }

    /** An empty part is no sound file: Muse could not read it. */
    @Test fun `a call that ends right where a part did leaves no empty part`() {
        val recordings = CallRecordings(folder.root, FakeSealer())
        val recorder = recorder(recordings)
        repeat(16) { recorder.room(halfMinute) }
        until("the next part is begun") { made.size == 2 }
        recorder.close()
        until("it is over") { made[1].ended }
        assertEquals(listOf("0-480.sealed"), files())
    }

    @Test fun `what there is stays when the encoder gives up`() {
        refuseAfter = 1
        val recordings = CallRecordings(folder.root, FakeSealer())
        val lost = CountDownLatch(1)
        val recorder = recorder(recordings) { lost.countDown() }
        repeat(17) { recorder.room(halfMinute) }
        assertTrue(lost.await(10, TimeUnit.SECONDS))
        assertTrue(recorder.broken)
        assertEquals(480, recordings.list().single().seconds)
    }
}
