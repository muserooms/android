package io.github.muserooms.talk.pictures

import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.state.ChatMedia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Test

class PictureCommandsTest {
    private var now = 1_000L
    private val pictures = FullPictures { now }
    private val muse = PictureCommands(pictures, { now }) {}
    private val shown get() = pictures.look.value.shown?.id

    private fun PictureCommands.told(action: String) = run(action).let { o -> o.keys().asSequence().associateWith(o::get) }
    private fun come() = pictures.have(listOf("a", "b", "c").map { ChatMedia(it, ChatMedia.Kind.IMAGE, it, "The $it") })

    @Test
    fun `Muse opens the newest, goes through them and closes`() {
        come()
        assertEquals(mapOf("full_screen" to true, "pictures" to 3, "shown" to 3, "title" to "The c"), muse.told("open"))
        muse.run("previous")
        assertEquals("b", shown)
        muse.run("next")
        assertEquals("c", shown)
        assertEquals(mapOf("full_screen" to false, "pictures" to 3), muse.told("close"))
    }

    /** The Echo Show and Muse hear the same words. */
    @Test
    fun `what the screen did by itself is not done twice`() {
        come()
        pictures.take("全画面で")
        pictures.take("前")
        now += 5_000
        assertEquals(2, muse.run("previous").getInt("shown"))
        assertEquals("b", shown)
        now += 15_000
        muse.run("previous")
        assertEquals("a", shown)
    }

    @Test
    fun `without a picture or with another word Muse hears why`() {
        assertEquals("not_found", assertThrows(CommandFailure::class.java) { muse.run("open") }.code)
        come()
        assertEquals("invalid_params", assertThrows(CommandFailure::class.java) { muse.run("bigger") }.code)
        assertFalse(pictures.look.value.at != null)
    }
}
