package io.github.muserooms.ui.full

import android.content.Context
import android.graphics.SurfaceTexture
import android.view.Gravity
import android.view.TextureView
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import io.github.muserooms.ui.room.ClipPlayer
import java.io.File
import kotlin.math.min
import kotlin.math.roundToInt

/** A video of the conversation, over and over. Without its sound: the microphone is open for the owner, and Muse may speak. */
internal class FullVideo(context: Context, private val file: File, override val title: String, override val place: FullContent.Place? = null) : FullContent {
    private val picture = TextureView(context)
    private val frame = FrameLayout(context).apply { addView(picture, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT, Gravity.CENTER)) }
    override val view: View = frame

    private val player = ClipPlayer(object : ClipPlayer.Events {
        override fun onSize(view: TextureView, videoW: Int, videoH: Int) = fit(videoW, videoH)
        override fun onShown() = Unit
        override fun onFinished() = Unit
        override fun onFailed(file: File, what: Int, extra: Int) = Unit
        override fun onUnplayable() = Unit
    })

    init {
        picture.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) = player.start(file, picture, s, loop = true)
            override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) = Unit
            override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean { player.stop(); return true }
            override fun onSurfaceTextureUpdated(s: SurfaceTexture) = Unit
        }
    }

    /** Whole, and as large as the screen lets it be. */
    private fun fit(videoW: Int, videoH: Int) {
        if (videoW <= 0 || videoH <= 0 || frame.width == 0) return
        val (w, h) = fitted(videoW, videoH, frame.width, frame.height)
        picture.layoutParams = FrameLayout.LayoutParams(w, h, Gravity.CENTER)
    }

    /** Its last frame stays to be seen. The one that comes may be a video too, and only one is decoded at a time. */
    override fun leaving() = player.stop()
    override fun gone() = player.stop()

    companion object {
        fun fitted(videoW: Int, videoH: Int, roomW: Int, roomH: Int): Pair<Int, Int> {
            val scale = min(roomW / videoW.toFloat(), roomH / videoH.toFloat())
            return (videoW * scale).roundToInt() to (videoH * scale).roundToInt()
        }
    }
}
