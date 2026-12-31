package io.github.muserooms.ui.call

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import io.github.muserooms.FakeControls
import io.github.muserooms.state.CallPhase
import io.github.muserooms.talk.TalkControls
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.homeState
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** A conversation with video: when the white opens, and when the live video takes the picture's place. */
@RunWith(RobolectricTestRunner::class)
class VideoStageTest {
    private val screen = OnScreen()
    private var shownOn: Surface? = null
    private val controls = FakeControls(homeState)
    private val talk = object : TalkControls by controls { override fun showVideoOn(surface: Surface?) { shownOn = surface } }
    private val stage = VideoStage(screen.activity, screen.geo, talk).also { screen.show(it.view) }
    private val picture = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
    private val talking = homeState.copy(callPhase = CallPhase.SPEAKING, talkHasVideo = true)
    private val live = talking.copy(liveVideoActive = true, liveVideoWidth = 720, liveVideoHeight = 1280)

    private fun all(v: View): List<View> = listOf(v) + ((v as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { all(g.getChildAt(it)) } }).orEmpty()
    private val video = all(stage.view).filterIsInstance<TextureView>().first()
    private val still = all(stage.view).filterIsInstance<ImageView>().first()

    @After
    fun done() = stage.release()

    /** The player draws [count] frames. */
    private fun frames(count: Int) { repeat(count) { video.surfaceTextureListener!!.onSurfaceTextureUpdated(video.surfaceTexture!!) }; screen.pass(1_000) }
    private fun ready() {
        video.setSurfaceTexture(SurfaceTexture(0))
        video.surfaceTextureListener!!.onSurfaceTextureAvailable(video.surfaceTexture!!, 960, 480)
    }

    /** How the white opens and closes is seen on the device: Robolectric does not run a circle's animation. */
    @Test
    fun `it is out of sight until a conversation with video`() {
        assertEquals(View.INVISIBLE, stage.view.visibility)
        stage.show(true)
        assertEquals(View.VISIBLE, stage.view.visibility)
    }

    @Test
    fun `Muse's picture stands there first, and the live video takes its place`() {
        stage.show(true); ready()
        assertNotNull("the video has where to go", shownOn)
        stage.render(talking, picture)
        frames(30)
        assertEquals("nothing live yet", 1f, still.alpha)
        stage.render(live, picture)
        frames(30)
        assertEquals(0f, still.alpha)
    }

    /** Not the last frame of the chat before. */
    @Test
    fun `in another chat her picture is back until its video comes`() {
        stage.show(true); ready()
        stage.render(live, picture); frames(30)
        stage.render(talking.copy(callPhase = CallPhase.CONNECTING), picture)
        assertEquals(1f, still.alpha)
        stage.render(live, picture); frames(30)
        assertEquals(0f, still.alpha)
    }

    @Test
    fun `when its view goes the video has nowhere to go`() {
        ready()
        video.surfaceTextureListener!!.onSurfaceTextureDestroyed(video.surfaceTexture!!)
        assertNull(shownOn)
    }

    @Test
    fun `without a picture an orb stands for her`() {
        stage.show(true)
        stage.render(talking, null)
        assertEquals(View.GONE, still.visibility)
        stage.setLevel(talking, 900)
        stage.render(talking, picture)
        assertEquals(View.VISIBLE, still.visibility)
    }
}
