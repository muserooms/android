package io.github.muserooms.room

import io.github.muserooms.muse.protocol.CommandFailure
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Which of the room's files shows by day and by night. */
class SceneStoreTest {
    @get:Rule val temp = TemporaryFolder()
    private lateinit var store: SceneStore

    @Before fun start() { store = SceneStore(File(temp.root, "room")) }

    private fun arrived(at: Long) = File(temp.root, "incoming-$at").apply { writeText("x"); setLastModified(at) }
    private fun scene(night: Boolean, at: Long, ext: String = "mp4") = store.putScene(arrived(at), night, ext).apply { setLastModified(at) }

    @Test
    fun `without a scene there is none`() {
        assertNull(store.background(night = false).file)
        assertNull(store.background(night = true).file)
    }

    @Test
    fun `the one there is shows day and night`() {
        val day = scene(night = false, at = 1_000)
        assertEquals(day, store.background(night = true).file)
        store.removeScene(night = false)
        val night = scene(night = true, at = 2_000)
        assertEquals(night, store.background(night = false).file)
    }

    /** Muse makes the day of a new room first; the night still saved is another room's. */
    @Test
    fun `a night older than the day does not show`() {
        scene(night = true, at = 1_000)
        val day = scene(night = false, at = 2_000)
        assertEquals(day, store.background(night = true).file)
        val night = scene(night = true, at = 3_000)
        assertEquals(night, store.background(night = true).file)
        assertEquals(day, store.background(night = false).file)
    }

    @Test
    fun `a new scene takes the old one's place, whatever its kind`() {
        scene(night = false, at = 1_000)
        val picture = scene(night = false, at = 2_000, ext = "png")
        assertEquals(RoomBackground(picture, SceneKind.IMAGE, 2_000), store.background(night = false))
        assertEquals(listOf(picture), store.dir.listFiles()!!.filter { it.isFile })
    }

    /** As when the storage is full. */
    @Test
    fun `what cannot be kept leaves the one there was`() {
        val day = scene(night = false, at = 1_000)
        store.putClip(arrived(1_000), "wave", "mp4")
        val lost = File(temp.root, "never-arrived")
        assertThrows(CommandFailure::class.java) { store.putScene(lost, false, "mp4") }
        assertThrows(CommandFailure::class.java) { store.putScene(lost, false, "png") }
        assertThrows(CommandFailure::class.java) { store.putClip(lost, "wave", "webm") }
        assertEquals(day, store.background(night = false).file)
        assertEquals("wave.mp4", store.clip("wave")?.name)
    }

    @Test
    fun `a clip of another kind takes the place of the old one`() {
        store.putClip(arrived(1_000), "wave", "mp4")
        store.putClip(arrived(2_000), "wave", "webm")
        assertEquals(listOf("wave.webm"), store.clipsDir.list()!!.toList())
    }

    @Test
    fun `clips are found by name until they are removed`() {
        store.putClip(arrived(1_000), "wave", "mp4")
        assertEquals(listOf("wave"), store.clipNames())
        assertEquals("wave.mp4", store.clip("wave")?.name)
        assertTrue(store.removeClip("wave"))
        assertFalse(store.removeClip("wave"))
        assertTrue(store.clipNames().isEmpty())
    }

    @Test
    fun `clips under an older name get the one of now`() {
        store.putClip(arrived(1_000), "listening", "mp4")
        store.renameOldClips()
        assertEquals(listOf("listen"), store.clipNames())
    }
}
