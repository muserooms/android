package io.github.muserooms.base

import io.github.muserooms.muse.protocol.SecretSealer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class SealedFileTest {
    @get:Rule val folder = TemporaryFolder()

    private var broken = false
    private val sealer = object : SecretSealer {
        override fun seal(plain: ByteArray) = if (broken) throw IOException() else flip(plain)
        override fun open(sealed: ByteArray) = if (broken) throw IOException() else flip(sealed)
        private fun flip(b: ByteArray) = ByteArray(b.size) { (b[it].toInt() xor 0x5a).toByte() }
    }
    private val sealed by lazy { File(folder.root, "log.sealed") }
    private val plain by lazy { File(folder.root, "log.json") }
    private val file by lazy { SealedFile(sealed, plain, sealer) }

    @Test
    fun `what is written comes back and is not in the open`() {
        assertNull(file.read())
        file.write("通知")
        assertEquals("通知", file.read())
        assertFalse(sealed.readBytes().contentEquals("通知".toByteArray()))
    }

    @Test
    fun `an older version's open file moves over`() {
        plain.writeText("old")
        assertEquals("old", file.read())
        assertFalse(plain.exists())
        assertEquals("old", file.read())
    }

    @Test
    fun `the open file stays until the encrypted one is written`() {
        plain.writeText("old")
        broken = true
        assertEquals("old", file.read())
        assertTrue(plain.exists())
        broken = false
        file.write("old and new")
        assertFalse(plain.exists())
        broken = true
        assertThrows(IOException::class.java) { file.read() }
    }

    @Test
    fun `deleting takes both`() {
        file.write("new")
        plain.writeText("old")
        file.delete()
        assertNull(file.read())
    }

    @Test
    fun `a text that cannot be read for now is not written over`() {
        file.write("kept")
        broken = true
        assertThrows(IOException::class.java) { file.read() }
        broken = false
        assertTrue(file.waiting)
        assertThrows(IOException::class.java) { file.write("new") }
        assertEquals("kept", file.read())
        file.write("kept and new")
        assertEquals("kept and new", file.read())
    }

    @Test
    fun `a spoiled text gives way to a new one`() {
        sealed.writeText("x")
        val spoiled = object : SecretSealer by sealer {
            override fun open(sealed: ByteArray): ByteArray = throw javax.crypto.AEADBadTagException()
        }
        val f = SealedFile(sealed, plain, spoiled)
        assertThrows(javax.crypto.AEADBadTagException::class.java) { f.read() }
        assertFalse(f.waiting)
        f.write("new")
        assertEquals("new", file.read())
    }

    @Test
    fun `deleting does not wait for a text that cannot be read`() {
        file.write("kept")
        broken = true
        assertThrows(IOException::class.java) { file.read() }
        broken = false
        file.delete()
        assertFalse(file.waiting)
        assertNull(file.read())
    }
}
