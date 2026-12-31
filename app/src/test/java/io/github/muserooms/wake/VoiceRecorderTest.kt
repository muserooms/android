package io.github.muserooms.wake

import android.app.Application
import io.github.muserooms.FakeSealer
import io.github.muserooms.voice.VoiceSamples
import java.io.File
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The recordings of the wake word, as ADB lists, takes out and deletes them. */
@RunWith(RobolectricTestRunner::class)
class VoiceRecorderTest {
    @get:Rule val disk = TemporaryFolder()
    private val app: Application = RuntimeEnvironment.getApplication()
    private val asked = mutableListOf<Triple<String, List<String>, Int>>()
    private lateinit var samples: VoiceSamples

    /** The app's own recordings need Android's keystore, which is not on the computer. */
    private val kept = VoiceRecorder::class.java.getDeclaredField("kept").apply { isAccessible = true }
    private var before: Any? = null

    @Before
    fun madeUp() {
        samples = VoiceSamples(disk.root, FakeSealer())
        before = kept.get(VoiceRecorder)
        kept.set(VoiceRecorder, samples)
        samples.add("owner", byteArrayOf(1, 0)); samples.add("owner", byteArrayOf(2, 0)); samples.add("other", byteArrayOf(3, 0))
    }

    @After
    fun done() = kept.set(VoiceRecorder, before)

    private fun adb(op: String, who: String = "owner", phrase: String = "", taken: Boolean = true) =
        VoiceRecorder.command(app, op, who, phrase, 20) { person, phrases, count -> asked += Triple(person, phrases, count); taken }

    @Test
    fun `they are counted for each person, and one person's can go`() {
        assertEquals("OK: other 1, owner 2", adb("list"))
        assertEquals(3, VoiceRecorder.count(listOf("owner", "other")))
        assertEquals("OK", adb("delete"))
        assertEquals("OK: other 1", adb("list"))
        VoiceRecorder.delete(listOf("other"))
        assertEquals(0, VoiceRecorder.count(listOf("owner", "other")))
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
    fun `several phrases are asked for in turn, and a refusal is told`() {
        assertEquals("OK: recording", adb("record", phrase = "one | two"))
        assertEquals(Triple("owner", listOf("one", "two"), 20), asked.single())
        assertEquals("ERROR: busy, or wrong values", adb("record", taken = false))
        assertEquals("ERROR: unknown op", adb("sing"))
    }
}
