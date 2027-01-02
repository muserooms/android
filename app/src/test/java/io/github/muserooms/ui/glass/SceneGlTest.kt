package io.github.muserooms.ui.glass

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import io.github.muserooms.ui.OnScreen
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * The scene's life without a GPU: the calls to GL do nothing on the computer, but a step that throws would end the glass.
 * What it draws is looked at on the device.
 */
@RunWith(RobolectricTestRunner::class)
class SceneGlTest {
    private val screen = OnScreen()
    private var told = 0
    private val scene = SceneGl { told++ }.also { s -> screen.until { s.input != null || s.failed } }
    private val room = SurfaceTexture(0)
    private val card = SurfaceTexture(0)
    private fun pane(w: Int = 150) = SceneGl.Pane(card, w, 100, ScenePart(0f, 0f, 0.5f, 0.5f))

    @After
    fun done() = scene.release()

    /** Returns once all that was asked before is done. Twice, as the word of a frame only puts its drawing in the queue. */
    private fun drawn() = repeat(2) { scene.leave(SurfaceTexture(0)) }

    /** The player has drawn a frame of the video. */
    private fun frame() {
        val told = SurfaceTexture::class.java.getDeclaredField("mOnFrameAvailableHandler").apply { isAccessible = true }.get(scene.input) as android.os.Handler
        told.sendEmptyMessage(0)
    }

    @Test
    fun `it is ready once, with a place for the video`() {
        screen.settle()
        assertNotNull(scene.input)
        assertEquals(1, told)
        assertFalse(scene.failed)
    }

    @Test
    fun `a picture is behind the cards, also when they move and change their size`() {
        scene.setPicture(Bitmap.createBitmap(1440, 480, Bitmap.Config.ARGB_8888))
        scene.setPanes(listOf(pane())); scene.setPanes(listOf(pane(200))); scene.setPanes(emptyList())
        drawn()
        assertFalse(scene.failed)
    }

    @Test
    fun `a video goes to the room and behind the cards, frame by frame`() {
        scene.showOn(room)
        scene.setVideoSize(960, 480)
        scene.setPanes(listOf(pane()))
        repeat(3) { frame() }
        scene.setVideoSize(1280, 640)
        frame()
        drawn()
        assertFalse(scene.failed)
        // Its views go, and the video goes on without them.
        scene.leave(card); scene.leave(room)
        frame(); drawn()
        assertFalse(scene.failed)
    }

    /** A view's texture, and the size its next picture will have. */
    private class ViewTexture : SurfaceTexture(0) {
        @Volatile var size = 0 to 0
        override fun setDefaultBufferSize(width: Int, height: Int) { size = width to height }
    }

    @Test
    fun `a view that takes its own size when it comes back gets the right one with the next frame`() {
        val room = ViewTexture()
        val card = ViewTexture()
        scene.showOn(room)
        scene.setVideoSize(1440, 480)
        scene.setPanes(listOf(SceneGl.Pane(card, 75, 50, ScenePart(0f, 0f, 0.5f, 0.5f))))
        frame(); drawn()
        // Android does this, and tells nobody, when the app was behind another one.
        room.setDefaultBufferSize(960, 480)
        card.setDefaultBufferSize(150, 100)
        frame(); drawn()
        assertEquals(1440 to 480, room.size)
        assertEquals(75 to 50, card.size)
    }

    @Test
    fun `after its end there is no place for a video, and nothing waits for it`() {
        scene.release()
        screen.until { scene.failed }
        assertNull(scene.input)
        val from = System.nanoTime()
        scene.leave(room)
        scene.setPanes(listOf(pane()))
        assertTrue(System.nanoTime() - from < 400_000_000L)
    }
}
