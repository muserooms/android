package io.github.muserooms.ui.glass

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.SurfaceTexture
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.room.RoomView
import java.io.File
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** When a card is glass. GL draws nothing on the computer; how the glass looks is seen on the device. */
@RunWith(RobolectricTestRunner::class)
class LiveGlassTest {
    @get:Rule val temp = TemporaryFolder()
    private val screen = OnScreen()
    private val room = RoomView(screen.activity, screen.geo).also { screen.show(it) }
    private val glass = LiveGlass(room, room.scene)
    private val card = FrameLayout(screen.activity).also { glass.frost(it, 20f, 0x33FFFFFF); screen.show(it, 300, 200) }
    private val pane = card.getChildAt(0) as TextureView

    init {
        screen.until { room.scene.input != null || room.scene.failed }
        pane.setSurfaceTexture(SurfaceTexture(0))
    }

    @After
    fun done() = room.release()

    /** Before each frame of the screen. */
    private fun frame() { room.viewTreeObserver.dispatchOnPreDraw(); screen.pass(50) }
    private fun showRoom() {
        val file = File(temp.root, "room.png")
        file.outputStream().use { Bitmap.createBitmap(1440, 480, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }.compress(Bitmap.CompressFormat.PNG, 100, it) }
        room.setScene(file, isVideo = false)
        screen.until { room.sceneBox() != null }
    }

    @Test
    fun `a card is glass while there is a room behind it`() {
        frame()
        assertEquals("nothing to see through it", 0f, pane.alpha)
        showRoom(); frame()
        assertEquals(1f, pane.alpha)
        assertFalse("drawing it did not fail", room.scene.failed)
        // A pane that goes takes nothing with it.
        pane.surfaceTextureListener!!.onSurfaceTextureDestroyed(pane.surfaceTexture!!)
        frame()
        assertFalse(room.scene.failed)
    }

    @Test
    fun `a card that is gone is let alone`() {
        glass.forget(card)
        showRoom()
        pane.alpha = 0.5f
        frame()
        assertEquals(0.5f, pane.alpha)
    }

    /** Else the card would be see-through, and its words hard to read. */
    @Test
    fun `without GL the cards are plain`() {
        room.scene.release()
        screen.until { room.scene.failed }
        frame()
        assertEquals(View.INVISIBLE, pane.visibility)
        assertEquals(Color.rgb(0x4A, 0x4D, 0x55), (card.background as android.graphics.drawable.ColorDrawable).color)
    }
}
