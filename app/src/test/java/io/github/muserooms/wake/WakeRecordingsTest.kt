package io.github.muserooms.wake

import io.github.muserooms.FakeSealer
import io.github.muserooms.audio.EarconPlayer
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
    private val recorder = VoiceRecorder({ app }, EarconPlayer { 1f }) { samples }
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

    private val words = WakeWordSetup(recorder, WakeWords({ null }), room)

    @Before
    fun recorded() {
        app.getSharedPreferences("wake_word_setup", 0).edit().putString("phrase", "ねえミューズ").putString("reading", "ねえ ミューズ").commit()
        for (ms in listOf(100, 200)) samples.add(WakeCourse.WORD, ByteArray(ms * 48))
    }

    @After
    fun forget() {
        words.forget(app)
        folder.deleteRecursively()
    }

    /** The store has deleted the folder by then; a phrase said just before is written only now. */
    @Test
    fun `nothing of the last owner's voice comes back after they are gone`() {
        recorder.enrollment.begin(listOf(VoiceEnrollment.Line(WakeCourse.WORD, "ねえミューズ", VoiceEnrollment.Place.entries.first())))
        folder.deleteRecursively()
        samples.add(WakeCourse.WORD, ByteArray(4_800))
        val feature = WakeWordFeature({ words }) {}
        runBlocking { feature.forgetOwner(app) }
        assertEquals(false, recorder.enrollment.active)
        assertEquals(false, folder.exists())
        assertTrue("the plain copies for adb go, too", feature.ownerFiles(File("files")).any { it.name == "voice-export" })
    }

    private fun sendWithAYes(): Throwable? = runBlocking {
        withTimeout(10_000) {
            val run = async { runCatching { words.send(app) } }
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
        assertEquals("sent", words.status(app).getString("setup"))
        assertEquals("they stay until the new word is in use", 2, recorder.count(WakeCourse.KINDS))
    }

    /** Muse must not train with a part of them. */
    @Test
    fun `when one of them cannot be read none is sent`() {
        File(folder, "${WakeCourse.WORD}/03.sealed").mkdirs()
        assertEquals("failed", (sendWithAYes() as CommandFailure).code)
        assertTrue(sent.isEmpty())
        assertEquals("none", words.status(app).getString("setup"))
    }
}
