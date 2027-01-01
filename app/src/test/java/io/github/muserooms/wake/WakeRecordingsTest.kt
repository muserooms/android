package io.github.muserooms.wake

import io.github.muserooms.FakeSealer
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.voice.VoiceEnrollment
import io.github.muserooms.voice.VoiceSamples
import io.github.muserooms.voice.WakeCourse
import java.io.File
import java.util.zip.ZipInputStream
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** What leaves the device when the owner agrees to send their voice: all of the recordings, or nothing. */
@RunWith(RobolectricTestRunner::class)
class WakeRecordingsTest {
    private class Sent(val text: String, val mime: String, val files: Map<String, ByteArray>)

    private val app = RuntimeEnvironment.getApplication()
    private val folder = File(app.filesDir, "recordings-of-this-test")
    /** With a keystore of the test's own, as Android's is not here. */
    private val samples = VoiceSamples(folder, FakeSealer())
    private val kept = VoiceRecorder::class.java.getDeclaredField("kept").apply { isAccessible = true }
    private val before = kept.get(VoiceRecorder)
    private val sent = mutableListOf<Sent>()
    private val room = object : WakeWordSetup.Room {
        override val readyToRecord = false
        override fun record(lines: List<VoiceEnrollment.Line>) = error("must not record")
        override suspend fun sendToChat(text: String, mime: String, name: String, bytes: ByteArray) {
            val files = ZipInputStream(bytes.inputStream()).use { zip -> generateSequence { zip.nextEntry }.associate { it.name to zip.readBytes() } }
            sent += Sent(text, mime, files)
        }
        override fun use(word: ByteArray) = error("must not be used")
    }

    @Before
    fun recorded() {
        kept.set(VoiceRecorder, samples)
        app.getSharedPreferences("wake_word_setup", 0).edit().putString("phrase", "ねえミューズ").putString("reading", "ねえ ミューズ").commit()
        for (ms in listOf(100, 200)) samples.add(WakeCourse.WORD, ByteArray(ms * 48))
    }

    @After
    fun forget() {
        kept.set(VoiceRecorder, before)
        WakeWordSetup.forget(app)
        folder.deleteRecursively()
    }

    private fun sendWithAYes(): Throwable? = runBlocking {
        withTimeout(10_000) {
            val run = async { runCatching { WakeWordSetup.send(app, room) } }
            WakeAsk.question.first { it != null }!!.answer(true)
            run.await().exceptionOrNull()
        }
    }

    @Test
    fun `a yes sends every recording in its order, once`() {
        assertNull(sendWithAYes())
        val one = sent.single()
        assertEquals("application/zip", one.mime)
        assertTrue(one.text, "ねえミューズ" in one.text)
        val wavs = one.files.filterKeys { it.endsWith(".wav") }.toSortedMap().values.toList()
        // What the training takes: 16 kHz, 16-bit, in the order they were spoken.
        assertEquals(listOf(100, 200), wavs.map { (it.size - VoiceSamples.HEADER) / 32 })
        assertEquals("sent", WakeWordSetup.status(app).getString("setup"))
        assertEquals("they stay until the new word is in use", 2, VoiceRecorder.count(WakeCourse.KINDS))
    }

    /** Muse must not train with a part of them. */
    @Test
    fun `when one of them cannot be read none is sent`() {
        File(folder, "${WakeCourse.WORD}/03.sealed").mkdirs()
        assertEquals("failed", (sendWithAYes() as CommandFailure).code)
        assertTrue(sent.isEmpty())
        assertEquals("none", WakeWordSetup.status(app).getString("setup"))
    }
}
