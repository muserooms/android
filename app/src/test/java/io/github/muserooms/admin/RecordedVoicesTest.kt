package io.github.muserooms.admin

import android.app.Application
import io.github.muserooms.FakeSealer
import io.github.muserooms.audio.EarconPlayer
import io.github.muserooms.voice.VoiceSamples
import io.github.muserooms.wake.VoiceRecorder
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The recordings of the wake word, as ADB lists, takes out and deletes them. */
@RunWith(RobolectricTestRunner::class)
class RecordedVoicesTest {
    @get:Rule val disk = TemporaryFolder()
    private val app: Application = RuntimeEnvironment.getApplication()
    private val asked = mutableListOf<Triple<String, List<String>, Int>>()
    /** With a keystore of the test's own, as Android's is not on the computer. */
    private val samples by lazy { VoiceSamples(disk.root, FakeSealer()) }
    private val recorder = VoiceRecorder({ app }, EarconPlayer { 1f }) { samples }

    @Before
    fun madeUp() {
        samples.add("owner", byteArrayOf(1, 0)); samples.add("owner", byteArrayOf(2, 0)); samples.add("other", byteArrayOf(3, 0))
    }

    private fun adb(op: String, who: String = "owner", phrase: String = "", taken: Boolean = true) =
        RecordedVoices(recorder, app.filesDir) { person, phrases, count -> asked += Triple(person, phrases, count); taken }.run(op, who, phrase, 20)

    @Test
    fun `they are counted for each person, and one person's can go`() {
        assertEquals("OK: other 1, owner 2", adb("list"))
        assertEquals(3, recorder.count(listOf("owner", "other")))
        assertEquals("OK", adb("delete"))
        assertEquals("OK: other 1", adb("list"))
        recorder.delete(listOf("other"))
        assertEquals(0, recorder.count(listOf("owner", "other")))
    }

    /** Plain files are only for the moment they are fetched. */
    @Test
    fun `they are taken out as plain files, and those are deleted again`() {
        val folder = File(app.filesDir, "voice-export/owner")
        assertEquals("OK: 2 in ${folder.path}", adb("export"))
        assertEquals(listOf("01.wav", "02.wav"), folder.list()!!.sorted())
        assertArrayEquals(VoiceSamples.wav(byteArrayOf(2, 0)), File(folder, "02.wav").readBytes())
        adb("clear_export")
        assertFalse(folder.exists())
        assertEquals("the sealed ones stay", 2, samples.count("owner"))
    }

    @Test
    fun `a name that leads to another folder is refused, and nothing is deleted`() {
        // There from an earlier time, so that ".." leads somewhere.
        adb("export")
        for (who in listOf("..", "../..", "owner/../..", "")) assertThrows(IllegalArgumentException::class.java) { adb("export", who) }
        assertTrue(File(app.filesDir, "voice-export/owner/01.wav").exists())
    }

    @Test
    fun `several phrases are asked for in turn, and a refusal is told`() {
        assertEquals("OK: recording", adb("record", phrase = "one | two"))
        assertEquals(Triple("owner", listOf("one", "two"), 20), asked.single())
        assertEquals("ERROR: busy, or wrong values", adb("record", taken = false))
        assertEquals("ERROR: unknown op", adb("sing"))
    }
}
