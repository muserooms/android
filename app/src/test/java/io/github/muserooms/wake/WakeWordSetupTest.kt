package io.github.muserooms.wake

import io.github.muserooms.FakeContext
import io.github.muserooms.FakeSealer
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.voice.SpeechModelFile
import io.github.muserooms.voice.VoiceEnrollment
import io.github.muserooms.voice.WakeCourse
import io.github.muserooms.voice.WakeWish
import io.github.muserooms.voice.wakeFile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.AfterClass
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

/** A wake word of the owner's own: their voice leaves the device, and the word changes, only after their press. */
class WakeWordSetupTest {
    companion object {
        /** One for all: the recordings stay where the app first put them. */
        private val dir: File = Files.createTempDirectory("wake-setup").toFile()
        @AfterClass @JvmStatic fun clean() { dir.deleteRecursively() }
    }

    private val app = FakeContext(dir)
    private val setup = app.prefs("wake_word_setup").kept
    private val word = File(dir, "${VoiceRecorder.FOLDER}/${WakeCourse.WORD}")

    private val used = mutableListOf<ByteArray>()
    private val room = object : WakeWordSetup.Room {
        override val readyToRecord = false
        override fun record(lines: List<VoiceEnrollment.Line>) = error("must not record")
        override suspend fun sendToChat(text: String, mime: String, name: String, bytes: ByteArray) = error("must not be sent")
        override fun use(word: ByteArray) { used += word }
    }

    @Before fun start() {
        WakeWords.attachForTest(app, FakeSealer(), SpeechModelFile(File(dir, "model"),
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad") { _, _ -> "abc".toByteArray() })
        VoiceRecorder.initialize(app)
        VoiceRecorder.delete(WakeCourse.KINDS)
        setup.clear()
        setup["phrase"] = "ねえミューズ"; setup["reading"] = "ねえ ミューズ"
    }

    @After fun stop() = WakeWords.attachForTest(null)

    private fun recorded() { word.mkdirs(); File(word, "01.sealed").writeText("a voice") }

    /** Runs [step] and presses [yes] at its question; what Muse is told when it is refused. */
    private fun pressing(yes: Boolean?, what: WakeAsk.What, step: suspend () -> Unit): String? = runBlocking {
        val run = async { runCatching { step() } }
        val q = WakeAsk.question.first { it != null }!!
        assertEquals(what, q.what)
        assertEquals("ねえミューズ", q.phrase)
        q.answer(yes)
        (run.await().exceptionOrNull() as CommandFailure?)?.code
    }

    private fun refusal(step: suspend () -> Unit): String? = runBlocking { (runCatching { step() }.exceptionOrNull() as CommandFailure?)?.code }

    @Test fun aNoDeletesTheRecordingsInsteadOfSendingThem() {
        recorded()
        assertEquals("declined", pressing(false, WakeAsk.What.SEND) { WakeWordSetup.send(app, room) })
        assertEquals(0, VoiceRecorder.count(WakeCourse.KINDS))
        assertEquals("declined", WakeWordSetup.status(app).getString("setup"))
        // Muse asking once more finds nothing to send.
        assertEquals("not_found", refusal { WakeWordSetup.send(app, room) })
    }

    /** A phone call takes the card away; nobody said no. */
    @Test fun aQuestionThatWentWithoutAPressKeepsTheRecordings() {
        recorded()
        assertEquals("no_answer", pressing(null, WakeAsk.What.SEND) { WakeWordSetup.send(app, room) })
        assertEquals(1, VoiceRecorder.count(WakeCourse.KINDS))
        assertNull(WakeAsk.question.value)
    }

    @Test fun recordingsThatDoNotReachTheChatStayForAnotherTry() {
        recorded()
        val failing = object : WakeWordSetup.Room by room {
            override suspend fun sendToChat(text: String, mime: String, name: String, bytes: ByteArray) = withTimeout(1) { delay(60_000) }
        }
        assertEquals("failed", pressing(true, WakeAsk.What.SEND) { WakeWordSetup.send(app, failing) })
        assertEquals(1, VoiceRecorder.count(WakeCourse.KINDS))
    }

    /** Nobody in the room: the present word stays, and the file can be given again. */
    @Test fun aNewWordNobodyPressedForChangesNothing() {
        recorded()
        assertEquals("no_answer", pressing(null, WakeAsk.What.USE) { WakeWordSetup.add(app, room) { wakeFile() } })
        assertEquals(0, used.size)
        assertEquals(WakeWords.State(), WakeWords.state.value)
        assertEquals(1, VoiceRecorder.count(WakeCourse.KINDS))
    }

    @Test fun withoutTheSpeechModelTheOwnerIsNotAsked() {
        WakeWords.attachForTest(app, FakeSealer(), SpeechModelFile(File(dir, "no-model"), "00") { _, _ -> throw IOException("offline") })
        assertEquals("download_failed", refusal { WakeWordSetup.add(app, room) { wakeFile() } })
        assertNull(WakeAsk.question.value)
    }

    /** "Never mind" in the same conversation: the recording must not open when it ends. */
    @Test fun deletingTheRecordingsCallsOffTheOneThatWaits() {
        WakeWordSetup.record(app, WakeWish.of("ねえミューズ", "ねえ ミューズ"), room)
        assertEquals("waiting", WakeWordSetup.status(app).getString("setup"))
        WakeWordSetup.deleteRecordings(app)
        assertEquals("none", WakeWordSetup.status(app).getString("setup"))
        // Another may be asked for at once.
        WakeWordSetup.record(app, WakeWish.of("ねえミューズ", "ねえ ミューズ"), room)
        WakeWordSetup.forget(app)
    }

    @Test fun anotherQuestionOnScreenIsNoYesAndLosesNothing() = runBlocking {
        recorded()
        val other = async { WakeAsk.ask(WakeAsk.What.USE, "おーいミューズ", 60_000L) }
        val q = WakeAsk.question.first { it != null }!!
        assertEquals("no_answer", refusal { WakeWordSetup.send(app, room) })
        assertEquals(1, VoiceRecorder.count(WakeCourse.KINDS))
        q.answer(false)
        other.await()
        Unit
    }

    @Test fun aNoToTheNewWordChangesNothing() {
        recorded()
        assertEquals("declined", pressing(false, WakeAsk.What.USE) { WakeWordSetup.add(app, room) { wakeFile() } })
        assertEquals(WakeWords.State(), WakeWords.state.value)
        assertEquals(0, used.size)
        // They may still change their mind.
        assertEquals(1, VoiceRecorder.count(WakeCourse.KINDS))
    }

    @Test fun aYesTakesTheNewWordAndDeletesTheRecordings() {
        recorded()
        val word = wakeFile()
        assertNull(pressing(true, WakeAsk.What.USE) { WakeWordSetup.add(app, room) { word } })
        assertArrayEquals(word, used.single())
        assertEquals(0, VoiceRecorder.count(WakeCourse.KINDS))
        assertEquals("in_use", WakeWordSetup.status(app).getString("setup"))
    }

    @Test fun aWordTheOwnerDidNotRecordIsNotEvenAskedAbout() {
        assertEquals("invalid_file", refusal { WakeWordSetup.add(app, room) { wakeFile({ it.put("phrase", "おーいミューズ") }) } })
        assertEquals("invalid_file", refusal { WakeWordSetup.add(app, room) { "no wake word".toByteArray() } })
        setup.clear()
        assertEquals("not_found", refusal { WakeWordSetup.add(app, room) { error("must not be fetched") } })
        assertNull(WakeAsk.question.value)
        assertEquals(WakeWords.State(), WakeWords.state.value)
    }

    @Test fun aWordThatWakesTooEasilyIsNotRecorded() {
        assertEquals("invalid_params", refusal { WakeWordSetup.record(app, WakeWish.of("ねえ", "ねえ"), room) })
        assertEquals("ねえミューズ", setup["phrase"])
    }

    /** The conversation it was asked in ends, the card opens, and the owner closes it before the end. */
    @Test fun aRecordingTheOwnerBreaksOffIsNotKept() {
        recorded()
        val opened = CompletableDeferred<Int>()
        val ready = object : WakeWordSetup.Room by room {
            override val readyToRecord = true
            override fun record(lines: List<VoiceEnrollment.Line>): Boolean {
                opened.complete(VoiceRecorder.count(WakeCourse.KINDS))
                recorded()
                return true
            }
        }
        WakeWordSetup.record(app, WakeWish.of("ねえミューズ", "ねえ ミューズ"), ready)
        runBlocking {
            assertEquals("the ones of before are gone", 0, withTimeout(10_000) { opened.await() })
            withTimeout(10_000) { while (WakeWordSetup.status(app).getString("setup") != "none") delay(20) }
        }
        assertEquals(0, VoiceRecorder.count(WakeCourse.KINDS))
        assertNull("nothing to send", WakeAsk.question.value)
    }

    @Test fun aRecordingEndsWithTheApp() {
        setup["step"] = "RECORDING"
        assertEquals("none", WakeWordSetup.status(app).getString("setup"))
        setup["step"] = "SENT"
        assertEquals("sent", WakeWordSetup.status(app).getString("setup"))
        WakeWordSetup.forget(app)
        assertEquals("none", WakeWordSetup.status(app).getString("setup"))
    }
}
