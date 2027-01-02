package io.github.muserooms.ui.room

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.os.SystemClock
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import io.github.muserooms.ui.OnScreen
import java.io.File
import java.io.IOException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource

/** What the room shows and plays, and what comes next when a clip ends or fails. What it looks like is seen on the device. */
@RunWith(RobolectricTestRunner::class)
class RoomViewTest {
    @get:Rule val temp = TemporaryFolder()
    private val screen = OnScreen()
    private val players = mutableListOf<MediaPlayer>()
    private val room = RoomView(screen.activity, screen.geo)
    /** The view of the scene's video; Robolectric gives it nothing to draw on by itself. */
    private val video = room.getChildAt(1) as TextureView

    init {
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(10_000, 0) }
        ShadowMediaPlayer.setCreateListener { p, _ -> players += p }
        screen.show(room)
        video.setSurfaceTexture(SurfaceTexture(0))
        // GL has a thread of its own; it draws nothing on the computer.
        screen.until { room.scene.input != null || room.scene.failed }
        room.setActive(true)
    }

    @After
    fun done() {
        room.release()
        ShadowMediaPlayer.resetStaticState()
    }

    private fun clip(name: String) = File(temp.root, name).apply { writeText("video") }
    private fun picture(colour: Int) = File(temp.root, "room.png").also { file ->
        val bitmap = Bitmap.createBitmap(1440, 480, Bitmap.Config.ARGB_8888).apply { eraseColor(colour) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** What plays now, or null. */
    private val playing get() = players.lastOrNull()?.takeIf { shadowOf(it).state != ShadowMediaPlayer.State.END }
    private fun assertPlays(file: File) = assertEquals(file.name, DataSource.toDataSource(file.absolutePath), playing?.let { shadowOf(it).dataSource })

    @Test
    fun `until Muse has made a room it is empty, and bright behind the clock`() {
        assertFalse(room.hasScene)
        assertEquals(0.95f, room.cornerLuma())
        assertNull(room.sceneBox())
        assertNull(playing)
    }

    @Test
    fun `a picture fills the room, and the clock knows how bright it is`() {
        room.setScene(picture(Color.BLACK), isVideo = false)
        screen.until { room.sceneBox() != null }
        assertEquals("as high as the screen", 480f, room.sceneBox()!!.h, 1f)
        assertEquals(0f, room.cornerLuma()!!, 0.05f)
        assertNull(playing)
        room.setScene(null, isVideo = false)
        assertFalse(room.hasScene)
    }

    /** What was last seen is held over the room while the next clip starts. With no clip it must not stay. */
    private val held get() = room.getChildAt(3).visibility == View.VISIBLE

    @Test
    fun `a room that is taken away does not stay on the screen`() {
        room.setScene(picture(Color.BLACK), isVideo = false)
        screen.until { room.sceneBox() != null }
        screen.pass(1_000)
        assertFalse(held)
        room.setScene(null, isVideo = false)
        assertTrue("it fades", held)
        screen.pass(1_000)
        assertFalse(held)
    }

    @Test
    fun `what Muse was about to do when the room went away does not stay over it`() {
        room.setScene(picture(Color.BLACK), isVideo = false)
        screen.until { room.sceneBox() != null }
        screen.pass(1_000)
        room.playAction(clip("wave.mp4"))
        assertTrue(held)
        room.setActive(false); room.setActive(true)
        screen.pass(1_000)
        assertFalse(held)
    }

    @Test
    fun `the room's video plays on and on, and stops with the screen`() {
        val loop = clip("loop.mp4")
        room.setScene(loop, isVideo = true)
        assertPlays(loop)
        assertTrue(playing!!.isLooping)
        screen.settle()
        assertTrue(playing!!.isPlaying)
        val before = players.size
        room.setCall(true); room.setCall(false)
        assertEquals("a conversation does not start it anew", before, players.size)
        room.setActive(false)
        assertNull(playing)
        room.setActive(true)
        assertPlays(loop)
    }

    @Test
    fun `what Muse does plays once, then the room goes on`() {
        val loop = clip("loop.mp4"); val wave = clip("wave.mp4")
        room.setScene(loop, isVideo = true); screen.settle()
        room.playAction(wave)
        assertPlays(wave)
        assertFalse(playing!!.isLooping)
        screen.settle()
        shadowOf(playing!!).invokeCompletionListener()
        assertPlays(loop)
        assertEquals("one decoder at a time", 1, players.count { shadowOf(it).state != ShadowMediaPlayer.State.END })
    }

    @Test
    fun `asleep she sleeps, awake the room's own video is back`() {
        val loop = clip("loop.mp4"); val sleep = clip("sleep.mp4")
        room.setScene(loop, isVideo = true)
        room.setStateLoop(sleep)
        assertPlays(sleep)
        room.setStateLoop(null)
        assertPlays(loop)
    }

    /** Else the room would stand still until the app starts again. */
    @Test
    fun `a clip that fails is tried again, and a failed action is given up`() {
        val loop = clip("loop.mp4"); val wave = clip("wave.mp4")
        room.setScene(loop, isVideo = true); screen.settle()
        shadowOf(playing!!).invokeErrorListener(MediaPlayer.MEDIA_ERROR_UNKNOWN, 0)
        assertNull(playing)
        screen.pass(60_000)
        assertPlays(loop)
        room.playAction(wave)
        shadowOf(playing!!).invokeErrorListener(MediaPlayer.MEDIA_ERROR_UNKNOWN, 0)
        screen.pass(100)
        assertPlays(loop)
    }

    /** The decoder can stop without an error, and Muse stands still. */
    @Test
    fun `a clip that stands still or never starts is started anew`() {
        val loop = clip("loop.mp4")
        room.setScene(loop, isVideo = true); screen.settle()
        val still = playing!!
        still.pause()
        screen.pass(10_000)
        assertPlays(loop)
        assertTrue("another player", playing !== still && playing!!.isPlaying)

        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(10_000, 600_000) }
        val wave = clip("wave.mp4")
        room.playAction(wave)
        assertPlays(wave)
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(10_000, 0) }
        screen.pass(30_000)
        assertPlays(loop)
    }

    /** Robolectric's player tells no size by itself. */
    private fun MediaPlayer.tellSize(w: Int, h: Int) =
        (MediaPlayer::class.java.getDeclaredField("mOnVideoSizeChangedListener").apply { isAccessible = true }.get(this) as MediaPlayer.OnVideoSizeChangedListener).onVideoSizeChanged(this, w, h)

    @Test
    fun `a video covers the room whatever its shape`() {
        room.setScene(clip("loop.mp4"), isVideo = true); screen.settle()
        for ((w, h) in listOf(1680 to 720, 1280 to 720, 720 to 720)) {
            playing!!.tellSize(w, h)
            shadowOf(playing!!).invokeInfoListener(MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START, 0)
            screen.settle()
            val box = room.sceneBox()!!
            assertTrue("$w x $h: $box", box.h >= 479f)
            assertEquals("not pulled out of shape", w / h.toFloat(), box.w / box.h, 0.02f)
        }
    }

    @Test
    fun `a clip that cannot be opened is not the end of the room`() {
        val loop = clip("loop.mp4"); val broken = clip("broken.mp4")
        ShadowMediaPlayer.addException(DataSource.toDataSource(broken.absolutePath), IOException("broken"))
        room.setScene(loop, isVideo = true); screen.settle()
        room.playAction(broken)
        screen.pass(100)
        assertPlays(loop)
    }

    @Test
    fun `when its view goes the clip stops, and it is back with the view`() {
        val loop = clip("loop.mp4")
        room.setScene(loop, isVideo = true); screen.settle()
        val texture = video.surfaceTexture!!
        video.surfaceTextureListener!!.onSurfaceTextureDestroyed(texture)
        assertNull(playing)
        video.surfaceTextureListener!!.onSurfaceTextureAvailable(texture, 960, 480)
        assertPlays(loop)
    }

    @Test
    fun `a tap tells where, and a drag looks around`() {
        room.setScene(picture(Color.WHITE), isVideo = false)
        screen.until { room.sceneBox() != null }
        val taps = mutableListOf<Float>(); val drags = mutableListOf<Boolean>()
        room.onTap = { taps += it }; room.onDrag = { drags += it }
        touch(MotionEvent.ACTION_DOWN, 300f); touch(MotionEvent.ACTION_UP, 300f)
        assertEquals(listOf(300f), taps)
        val from = room.sceneBox()!!.x
        touch(MotionEvent.ACTION_DOWN, 300f)
        for (x in 310..500 step 10) touch(MotionEvent.ACTION_MOVE, x.toFloat())
        assertTrue("${room.sceneBox()!!.x} from $from", room.sceneBox()!!.x > from)
        touch(MotionEvent.ACTION_UP, 500f)
        assertEquals(listOf(true, false), drags)
        assertEquals("no tap", 1, taps.size)
    }

    private var downAt = 0L
    private fun touch(action: Int, x: Float) {
        if (action == MotionEvent.ACTION_DOWN) downAt = SystemClock.uptimeMillis()
        MotionEvent.obtain(downAt, SystemClock.uptimeMillis(), action, x, 300f, 0).let { room.dispatchTouchEvent(it); it.recycle() }
        screen.pass(16)
    }

    /** A tap there starts a conversation, whether the avatar could be fetched or not. */
    @Test
    fun `Muse's place is known before there is an avatar`() {
        val before = room.characterSpan()
        room.setAvatar(Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888), null)
        screen.settle()
        assertEquals(before, room.characterSpan())
        assertTrue("$before", before.first < 480f && before.second > 480f)
    }

    @Test
    fun `while the avatar downloads a ring waits, and then she stands in it`() {
        room.setLoading(true)
        assertTrue(room.waiting)
        room.setAvatar(Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888), null)
        room.setLoading(false)
        screen.settle()
        assertFalse(room.waiting)
        val (left, right) = room.characterSpan()
        assertTrue("$left to $right", left < 480f && right > 480f)
        fun shown(v: View): Boolean = v is RoundFrame && v.visibility == View.VISIBLE || v is ViewGroup && (0 until v.childCount).any { shown(v.getChildAt(it)) }
        assertTrue(shown(room))
    }
}
