package io.github.muserooms.ui.glass

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLUtils
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.Process
import android.util.Log
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Draws the room's video, and from the same frame the frosted glass of the cards over it, so the two never differ.
 * It has a thread of its own; all functions are called from the main thread. [ready] tells there that [input] is there,
 * or that GL has [failed], now or later.
 */
internal class SceneGl(private val ready: () -> Unit) {
    /** What one card shows: the [part] of the scene behind it, drawn to its [texture] of [w]x[h] px. */
    data class Pane(val texture: SurfaceTexture, val w: Int, val h: Int, val part: ScenePart)

    /** The player draws the video here; null until GL is up, or when there is none ([failed]). */
    @Volatile var input: SurfaceTexture? = null
        private set
    /** No GL: the player draws to the room's view itself, and the cards are plain. */
    @Volatile var failed = false
        private set

    private val main = Handler(Looper.getMainLooper())
    private val thread = HandlerThread("scene-gl", Process.THREAD_PRIORITY_DISPLAY).also { it.start() }
    private val gl = Handler(thread.looper)

    // The rest belongs to the GL thread.
    private class Output(val texture: SurfaceTexture, val surface: EGLSurface, val w: Int, val h: Int)

    private lateinit var egl: Egl
    private lateinit var video: Shader
    private lateinit var still: Shader
    private lateinit var paneShader: Shader
    private lateinit var blur: Blur
    private var videoTexture = 0
    private val videoMatrix = FloatArray(16)
    private var videoW = 0
    private var videoH = 0
    private var hasFrame = false
    private var room: SurfaceTexture? = null
    private var roomOutput: Output? = null
    private var picture: Bitmap? = null
    private var pictureTexture = 0
    private var panes = emptyList<Pane>()
    private val outputs = HashMap<SurfaceTexture, Output>()
    /** The blurred scene is not that of the frame that shows. */
    private var stale = true

    init {
        gl.post {
            try {
                egl = Egl()
                video = Shader.video()
                still = Shader.pane()
                paneShader = Shader.pane()
                blur = Blur()
                videoTexture = Shader.texture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES)
                input = SurfaceTexture(videoTexture).also { it.setOnFrameAvailableListener({ run(::onFrame) }, gl) }
                main.post(ready)
            } catch (e: Exception) {
                fail(e)
            }
        }
    }

    /** The room's view shows its video from [texture] on. */
    fun showOn(texture: SurfaceTexture) = run {
        room = texture
        openRoom()
        drawRoom()
    }

    /** The video is [w]x[h]. */
    fun setVideoSize(w: Int, h: Int) = run {
        if (videoW == w && videoH == h) return@run
        videoW = w
        videoH = h
        stale = true
        openRoom()
        drawRoom()
    }

    /** The scene behind the cards is this still picture, or the video when null. */
    fun setPicture(bitmap: Bitmap?) = run {
        if (picture === bitmap) return@run
        picture = bitmap
        stale = true
        if (bitmap != null && !bitmap.isRecycled) {
            egl.useNone()
            if (pictureTexture == 0) pictureTexture = Shader.texture(GLES20.GL_TEXTURE_2D)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, pictureTexture)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
        }
        drawPanes()
    }

    /** The cards on screen, and where they are now. */
    fun setPanes(now: List<Pane>) = run {
        panes = now
        drawPanes()
    }

    /** [texture] goes away with its view: nothing is drawn to it once this returns. */
    fun leave(texture: SurfaceTexture) {
        val done = CountDownLatch(1)
        val asked = gl.post {
            if (!failed) {
                panes = panes.filter { it.texture !== texture }
                outputs.remove(texture)?.let { egl.drop(it.surface) }
                if (room === texture) {
                    room = null
                    roomOutput?.let { egl.drop(it.surface) }
                    roomOutput = null
                }
            }
            done.countDown()
        }
        // Not after the release: nothing is drawn any more.
        if (asked) done.await(LEAVE_MS, TimeUnit.MILLISECONDS)
    }

    fun release() {
        gl.post {
            if (!failed) close()
            failed = true
        }
        thread.quitSafely()
    }

    private fun close() {
        input?.release()
        input = null
        (outputs.values + listOfNotNull(roomOutput)).forEach { egl.drop(it.surface) }
        outputs.clear()
        roomOutput = null
        egl.close()
    }

    /** The surfaces are let go first: the player takes the room's view over once [failed] is seen. */
    private fun fail(e: Exception) {
        Log.w(TAG, "no GL for the room; the cards are plain", e)
        if (::egl.isInitialized) runCatching { close() }
        failed = true
        main.post(ready)
    }

    private fun run(step: () -> Unit) {
        gl.post {
            if (failed) return@post
            try { step() } catch (e: Exception) { fail(e) }
        }
    }

    private fun onFrame() {
        // The last surface may have gone with its view.
        egl.useNone()
        val from = input ?: return
        from.updateTexImage()
        from.getTransformMatrix(videoMatrix)
        hasFrame = true
        if (picture == null) stale = true
        drawRoom()
        if (picture == null) drawPanes()
    }

    /** The room's surface has the video's own size; the view scales and moves it. */
    private fun openRoom() {
        val texture = room ?: return
        if (videoW <= 0 || videoH <= 0) return
        roomOutput?.let { egl.drop(it.surface) }
        texture.setDefaultBufferSize(videoW, videoH)
        roomOutput = egl.surface(texture)?.let { Output(texture, it, videoW, videoH) }
    }

    /**
     * What is drawn next goes to [to]. Its size is said each time: a view sets its own, and tells nobody, when the app
     * comes back from behind another one.
     */
    private fun begin(to: Output): Boolean {
        to.texture.setDefaultBufferSize(to.w, to.h)
        return egl.use(to.surface)
    }

    private fun drawRoom() {
        val to = roomOutput ?: return
        if (!hasFrame || !begin(to)) return
        video.draw(videoTexture, to.w, to.h, videoMatrix)
        egl.show(to.surface)
    }

    private fun drawPanes() {
        if (panes.isEmpty() || !freshen()) return
        for (pane in panes) {
            val to = output(pane) ?: continue
            if (!begin(to)) continue
            paneShader.draw(blur.texture, to.w, to.h, pane.part.matrix())
            egl.show(to.surface)
        }
    }

    /** Blurs the scene that shows, unless that is done; false without one. */
    private fun freshen(): Boolean {
        val shown = picture
        if (shown == null && (!hasFrame || videoW <= 0)) return false
        if (!stale) return true
        egl.useNone()
        if (shown != null) blur.run(shown.width, shown.height) { w, h -> still.draw(pictureTexture, w, h, TOP_FIRST) }
        else blur.run(videoW, videoH) { w, h -> video.draw(videoTexture, w, h, videoMatrix) }
        stale = false
        return true
    }

    private fun output(pane: Pane): Output? {
        val now = outputs[pane.texture]
        if (now != null && now.w == pane.w && now.h == pane.h) return now
        now?.let { egl.drop(it.surface) }
        pane.texture.setDefaultBufferSize(pane.w, pane.h)
        val made = egl.surface(pane.texture)?.let { Output(pane.texture, it, pane.w, pane.h) }
        if (made == null) outputs.remove(pane.texture) else outputs[pane.texture] = made
        return made
    }

    private companion object {
        const val TAG = "MuseRoomsGlass"
        const val LEAVE_MS = 500L
    }
}
