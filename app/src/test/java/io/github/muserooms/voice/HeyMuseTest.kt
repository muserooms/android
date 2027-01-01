package io.github.muserooms.voice

import io.github.muserooms.muse.wakeword.WakeSensitivity
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

/** Which model hears "Hey Muse": a fault with the Japanese one must never leave the device deaf. */
class HeyMuseTest {
    @get:Rule val temp = TemporaryFolder()
    private val shipped = File("src/main/res/raw/hey_muse_ja_en.pte").readBytes()
    private var language: String? = "ja"
    private var bundled: () -> ByteArray = { shipped }
    private var refuses: (File?) -> Boolean = { false }
    /** The models that were opened, null for Meta's. */
    private val opened = ArrayList<String?>()
    private val kept get() = File(temp.root, HeyMuse.FILE)
    private val heyMuse by lazy {
        HeyMuse(temp.root, { language }, { bundled() }) { _, file ->
            check(!refuses(file)) { "Cannot open or run the requested Hey Muse model" }
            opened += file?.name
            DeafEar
        }
    }
    private fun open() = heyMuse.open(WakeSensitivity.DEFAULT)

    @Test fun `in Japanese the model that is shipped is used, whole`() {
        open()
        assertEquals(listOf<String?>(HeyMuse.FILE), opened)
        assertArrayEquals(shipped, kept.readBytes())
        assertEquals("nothing else is left", listOf(HeyMuse.FILE), temp.root.list()!!.toList())
    }

    @Test fun `in any other language Meta's is used`() {
        for (other in listOf("en", "zh", null)) { language = other; open() }
        assertEquals(listOf(null, null, null), opened)
        assertFalse(kept.exists())
    }

    @Test fun `it is unpacked once, and again when it is damaged`() {
        var unpacked = 0
        bundled = { unpacked++; shipped }
        open(); open()
        assertEquals(1, unpacked)
        kept.writeBytes(shipped.copyOf(100))
        open()
        assertEquals(2, unpacked)
        assertArrayEquals(shipped, kept.readBytes())
    }

    @Test fun `Meta's takes over when the Japanese one cannot be unpacked or does not run`() {
        bundled = { throw IOException("no space") }
        open()
        bundled = { shipped.copyOf(100) }
        open()
        bundled = { shipped }
        refuses = { it != null }
        open()
        assertEquals(listOf(null, null, null), opened)
    }

    @Test fun `when Meta's does not run either, whoever asked is told`() {
        refuses = { true }
        assertThrows(IllegalStateException::class.java) { open() }
    }

    @Test fun `after a change of the language the other model is due, until it is opened`() {
        assertFalse("nothing is open yet", heyMuse.outdated)
        open()
        assertFalse(heyMuse.outdated)
        language = "en"
        assertTrue(heyMuse.outdated)
        open()
        assertFalse(heyMuse.outdated)
        language = "zh"
        assertFalse("still Meta's", heyMuse.outdated)
    }
}
