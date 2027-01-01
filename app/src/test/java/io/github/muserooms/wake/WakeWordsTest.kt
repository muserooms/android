package io.github.muserooms.wake

import io.github.muserooms.FakeContext
import io.github.muserooms.FakeSealer
import io.github.muserooms.muse.wakeword.WakeSensitivity
import io.github.muserooms.voice.DeafEar
import io.github.muserooms.voice.SpeechModelFile
import io.github.muserooms.voice.wakeFile
import java.io.File
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Which word wakes Muse: the owner's own only after their press, and then never anyone else's voice by itself. */
class WakeWordsTest {
    @get:Rule val temp = TemporaryFolder()
    private val sealer = FakeSealer()
    private var online = true
    private val app by lazy { FakeContext(temp.root) }
    private val file get() = File(temp.root, WakeWords.FILE)
    private val state get() = words.state.value

    private lateinit var words: WakeWords

    /** The app starts, with what was kept before. */
    @Before fun start() {
        words = WakeWords({ app }, { sealer }, { _ ->
            SpeechModelFile(File(temp.root, "model"), "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad") { _, _ -> if (online) "abc".toByteArray() else throw IOException("offline") }
        }).also { it.start() }
    }

    @Test fun aLearnedWordWaitsForTheOwnersPress() {
        assertEquals("ねえミューズ", words.install(wakeFile()))
        assertEquals(WakeWords.HEY_MUSE, state.phrase)
        start()
        assertFalse(state.useOwn)
        assertTrue(words.use(true))
        assertEquals("ねえミューズ", state.phrase)
        start()
        assertEquals("ねえミューズ", state.phrase)
    }

    @Test fun thereIsNothingToUseWithoutALearnedWord() {
        assertFalse(words.use(true))
        assertEquals(WakeWords.HEY_MUSE, state.phrase)
    }

    @Test fun aWordThatCannotRunMakesItDeafNotOpenToEveryone() {
        words.install(wakeFile()); words.use(true)
        sealer.busy = true
        start()
        assertTrue(state.useOwn)
        assertSame(DeafEar, words.openOrDeaf(WakeSensitivity.DEFAULT))
        assertTrue(state.unreadable)
        words.repair()
        assertTrue("still busy", state.unreadable)
        // The keystore answers again.
        sealer.busy = false
        words.repair()
        assertFalse(state.unreadable)
        assertEquals("ねえミューズ", state.phrase)
    }

    @Test fun aSpeechModelThatIsNotBackYetKeepsItDeaf() {
        words.install(wakeFile()); words.use(true)
        File(temp.root, "model").delete()
        online = false
        assertSame(DeafEar, words.openOrDeaf(WakeSensitivity.DEFAULT))
        words.repair()
        assertTrue(state.unreadable)
        online = true
        words.repair()
        assertFalse(state.unreadable)
    }

    @Test fun anUnusableFileLeavesTheWordAsItIs() {
        words.install(wakeFile()); words.use(true)
        val before = file.readBytes()
        assertThrows(IllegalArgumentException::class.java) { words.install("no wake word".toByteArray()) }
        File(temp.root, "model").delete()
        online = false
        assertThrows(IOException::class.java) { words.install(wakeFile({ it.put("phrase", "おーいミューズ") })) }
        assertEquals("ねえミューズ", state.phrase)
        assertEquals(before.toList(), file.readBytes().toList())
    }

    @Test fun theWordIsNotOnTheStorageAsItIs() {
        words.install(wakeFile())
        assertFalse("MRWAKE1" in file.readText(Charsets.ISO_8859_1))
    }

    @Test fun aDeletedWordIsGoneForGood() {
        words.install(wakeFile()); words.use(true)
        words.delete()
        assertEquals(WakeWords.State(), state)
        assertFalse(file.exists())
        start()
        assertEquals(WakeWords.State(), state)
    }
}
