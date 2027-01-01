package io.github.muserooms.wake

import android.content.Context
import io.github.muserooms.FakeContext
import io.github.muserooms.FakeSealer
import io.github.muserooms.audio.EarconPlayer
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.voice.SpeechModelFile
import io.github.muserooms.voice.VoiceEnrollment
import io.github.muserooms.voice.WakeCourse
import io.github.muserooms.voice.WakeWish
import io.github.muserooms.voice.wakeFile
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.AfterClass
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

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

    private val recorder = VoiceRecorder({ app }, EarconPlayer { 1f })
    private val wakeWords = with { _ -> SpeechModelFile(File(dir, "model"), "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad") { _, _ -> "abc".toByteArray() } }
    private val words = WakeWordSetup(recorder, wakeWords, room)

    private fun with(speech: (Context) -> SpeechModelFile) = WakeWords({ app }, { FakeSealer() }, speech).also { it.start() }

    @Before fun start() {
        recorder.delete(WakeCourse.KINDS)
        setup.clear()
        setup["phrase"] = "ねえミューズ"; setup["reading"] = "ねえ ミューズ"
    }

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
        assertEquals("declined", pressing(false, WakeAsk.What.SEND) { words.send(app) })
        assertEquals(0, recorder.count(WakeCourse.KINDS))
        assertEquals("declined", words.status(app).getString("setup"))
        // Muse asking once more finds nothing to send.
        assertEquals("not_found", refusal { words.send(app) })
    }

    /** A phone call takes the card away; nobody said no. */
    @Test fun aQuestionThatWentWithoutAPressKeepsTheRecordings() {
        recorded()
        assertEquals("no_answer", pressing(null, WakeAsk.What.SEND) { words.send(app) })
        assertEquals(1, recorder.count(WakeCourse.KINDS))
        assertNull(WakeAsk.question.value)
    }

    @Test fun recordingsThatDoNotReachTheChatStayForAnotherTry() {
        recorded()
        val failing = object : WakeWordSetup.Room by room {
            override suspend fun sendToChat(text: String, mime: String, name: String, bytes: ByteArray) = withTimeout(1) { delay(60_000) }
        }
        assertEquals("failed", pressing(true, WakeAsk.What.SEND) { WakeWordSetup(recorder, wakeWords, failing).send(app) })
        assertEquals(1, recorder.count(WakeCourse.KINDS))
    }

    /** Nobody in the room: the present word stays, and the file can be given again. */
    @Test fun aNewWordNobodyPressedForChangesNothing() {
        recorded()
        assertEquals("no_answer", pressing(null, WakeAsk.What.USE) { words.add(app) { wakeFile() } })
        assertEquals(0, used.size)
        assertEquals(WakeWords.State(), wakeWords.state.value)
        assertEquals(1, recorder.count(WakeCourse.KINDS))
    }

    @Test fun withoutTheSpeechModelTheOwnerIsNotAsked() {
        val offline = with { _ -> SpeechModelFile(File(dir, "no-model"), "00") { _, _ -> throw IOException("offline") } }
        val words = WakeWordSetup(recorder, offline, room)
        assertEquals("download_failed", refusal { words.add(app) { wakeFile() } })
        assertNull(WakeAsk.question.value)
    }

    /** "Never mind" in the same conversation: the recording must not open when it ends. */
    @Test fun deletingTheRecordingsCallsOffTheOneThatWaits() {
        words.record(app, WakeWish.of("ねえミューズ", "ねえ ミューズ"))
        assertEquals("waiting", words.status(app).getString("setup"))
        words.deleteRecordings(app)
        assertEquals("none", words.status(app).getString("setup"))
        // Another may be asked for at once.
        words.record(app, WakeWish.of("ねえミューズ", "ねえ ミューズ"))
        words.forget(app)
    }

    @Test fun anotherQuestionOnScreenIsNoYesAndLosesNothing() = runBlocking {
        recorded()
        val other = async { WakeAsk.ask(WakeAsk.What.USE, "おーいミューズ", 60_000L) }
        val q = WakeAsk.question.first { it != null }!!
        assertEquals("no_answer", refusal { words.send(app) })
        assertEquals(1, recorder.count(WakeCourse.KINDS))
        q.answer(false)
        other.await()
        Unit
    }

    @Test fun aNoToTheNewWordChangesNothing() {
        recorded()
        assertEquals("declined", pressing(false, WakeAsk.What.USE) { words.add(app) { wakeFile() } })
        assertEquals(WakeWords.State(), wakeWords.state.value)
        assertEquals(0, used.size)
        // They may still change their mind.
        assertEquals(1, recorder.count(WakeCourse.KINDS))
    }

    @Test fun aYesTakesTheNewWordAndDeletesTheRecordings() {
        recorded()
        val word = wakeFile()
        assertNull(pressing(true, WakeAsk.What.USE) { words.add(app) { word } })
        assertArrayEquals(word, used.single())
        assertEquals(0, recorder.count(WakeCourse.KINDS))
        assertEquals("in_use", words.status(app).getString("setup"))
    }

    @Test fun aWordTheOwnerDidNotRecordIsNotEvenAskedAbout() {
        assertEquals("invalid_file", refusal { words.add(app) { wakeFile({ it.put("phrase", "おーいミューズ") }) } })
        assertEquals("invalid_file", refusal { words.add(app) { "no wake word".toByteArray() } })
        setup.clear()
        assertEquals("not_found", refusal { words.add(app) { error("must not be fetched") } })
        assertNull(WakeAsk.question.value)
        assertEquals(WakeWords.State(), wakeWords.state.value)
    }

    @Test fun aWordThatWakesTooEasilyIsNotRecorded() {
        assertEquals("invalid_params", refusal { words.record(app, WakeWish.of("ねえ", "ねえ")) })
        assertEquals("ねえミューズ", setup["phrase"])
    }

    /** The conversation it was asked in ends, the card opens, and the owner closes it before the end. */
    @Test fun aRecordingTheOwnerBreaksOffIsNotKept() {
        recorded()
        val opened = CompletableDeferred<Int>()
        val ready = object : WakeWordSetup.Room by room {
            override val readyToRecord = true
            override fun record(lines: List<VoiceEnrollment.Line>): Boolean {
                opened.complete(recorder.count(WakeCourse.KINDS))
                recorded()
                return true
            }
        }
        val words = WakeWordSetup(recorder, wakeWords, ready)
        words.record(app, WakeWish.of("ねえミューズ", "ねえ ミューズ"))
        runBlocking {
            assertEquals("the ones of before are gone", 0, withTimeout(10_000) { opened.await() })
            withTimeout(10_000) { while (words.status(app).getString("setup") != "none") delay(20) }
        }
        assertEquals(0, recorder.count(WakeCourse.KINDS))
        assertNull("nothing to send", WakeAsk.question.value)
    }

    @Test fun aRecordingEndsWithTheApp() {
        setup["step"] = "RECORDING"
        assertEquals("none", words.status(app).getString("setup"))
        setup["step"] = "SENT"
        assertEquals("sent", words.status(app).getString("setup"))
        words.forget(app)
        assertEquals("none", words.status(app).getString("setup"))
    }
}
