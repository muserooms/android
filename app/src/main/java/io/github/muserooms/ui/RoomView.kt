package io.github.muserooms.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.graphics.drawable.BitmapDrawable
import android.os.SystemClock
import android.util.Log
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import io.github.muserooms.R
import io.github.muserooms.room.Pictures
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.ui.glass.SceneBox
import io.github.muserooms.ui.glass.SceneGl
import io.github.muserooms.ui.room.ClipPlayer
import io.github.muserooms.ui.room.ClipWatch
import io.github.muserooms.ui.room.HeldFrame
import io.github.muserooms.ui.room.PicturePlace
import io.github.muserooms.ui.room.RetryWait
import io.github.muserooms.ui.room.RoundFrame
import io.github.muserooms.ui.room.SceneClips
import io.github.muserooms.ui.room.SceneFrames
import io.github.muserooms.ui.room.ScenePan
import io.github.muserooms.ui.room.SceneSlide
import io.github.muserooms.ui.room.coverScale
import io.github.muserooms.ui.room.emptyRoomPicture
import io.github.muserooms.ui.room.insideScale
import io.github.muserooms.ui.room.scenePicture
import java.io.File
import java.util.concurrent.Executors

/**
 * The standby scene, all of it made by Muse: a looping video (or a picture) of Muse in
 * a room, centre-cropped to fill the panel, plus one-shot action clips Muse made that
 * play over it and hand back to the loop. Until Muse has made a scene, the official
 * idle clip plays in a round frame instead.
 * The scene is in screen px; the round frame follows the app's scale ([geo]).
 *
 * This view wires the parts in `ui/room/`: what plays ([SceneClips]), the player ([ClipPlayer]) and
 * its watchdog ([ClipWatch]), the sideways slide ([SceneSlide]) and the held frame ([HeldFrame]).
 */
class RoomView @JvmOverloads constructor(
    context: Context,
    private val geo: ScreenGeometry = ScreenGeometry.current,
) : FrameLayout(context) {
    private companion object {
        const val TAG = "MuseRoomsRoom"
    }

    private val clips = SceneClips()

    /** The empty white room, there until Muse makes one; Muse's round frame stands in it. */
    private val backdrop = ImageView(context).apply {
        setImageResource(R.drawable.room_empty)
        scaleType = ImageView.ScaleType.MATRIX
    }
    // Not opaque: a scene moved over shows the room's edge colour behind it, not black.
    private val video = TextureView(context).apply { isOpaque = false }
    private val picture = ImageView(context).apply {
        scaleType = ImageView.ScaleType.MATRIX
        visibility = View.GONE
    }
    private val held = HeldFrame(context)
    /** Draws the video, and the cards' glass with it. */
    internal val scene: SceneGl = SceneGl { onSceneGl() }
    private val circle = RoundFrame(context, geo)

    private val player = ClipPlayer(PlayerEvents())
    private val frames = SceneFrames(this, video, picture) { playsVideo }
    private val retry = RetryWait()
    /** A new scene blends in slowly; clips swap almost at once. */
    private var slowBlend = false
    private val decoder = Executors.newSingleThreadExecutor()

    private val playsVideo: Boolean get() = player.view === video

    private val watch = ClipWatch(player)
    private val watchdog = object : Runnable {
        override fun run() {
            postDelayed(this, ClipWatch.EVERY_MS)
            checkPlayback()
        }
    }

    init {
        setBackgroundColor(0xFF11172E.toInt())
        for (layer in listOf(backdrop, video, picture, held.view)) {
            addView(layer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        }
        circle.addTo(this)
        val listener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) = refresh()
            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = player.repeatSize()
            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                player.stop()
                return true
            }
            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
        }
        video.surfaceTextureListener = object : TextureView.SurfaceTextureListener by listener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                scene.showOn(st)
                refresh()
            }
            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                scene.showOn(st)
                player.repeatSize()
            }
            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                player.stop()
                scene.leave(st)
                return true
            }
        }
        circle.video.surfaceTextureListener = listener
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        removeCallbacks(watchdog)
        postDelayed(watchdog, ClipWatch.EVERY_MS)
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(watchdog)
        circle.stopPulse()
        super.onDetachedFromWindow()
    }

    // What to show

    val hasScene: Boolean get() = clips.scene != null
    /** Changes whenever the room behind changes (another scene, a remade one, or the empty room). */
    val sceneKey: Long get() = clips.sceneKey
    /** True while the waiting ring is up (no avatar yet, one on its way). */
    val waiting: Boolean get() = clips.waiting

    /** With no room yet and nothing else on screen, Muse stands in the middle (the notice line says how to get a room). */
    var centred = false
        private set

    fun setCentred(on: Boolean) {
        centred = on
    }

    /** The scene Muse made (a picture or a video loop), or null to fall back to the round idle clip. */
    fun setScene(file: File?, isVideo: Boolean) {
        val stamp = file?.lastModified() ?: 0L
        if (!clips.setScene(file, isVideo, stamp)) return
        holdFrame()
        slowBlend = true
        edgeSide = 0
        player.stop()
        if (file != null && !isVideo) loadPicture(file, stamp) else picture.setImageDrawable(null)
        refresh()
    }

    /**
     * Decodes off the UI thread (a 1440x480 picture takes tens of ms here); the frozen last
     * frame stays up until the picture is ready.
     */
    private fun loadPicture(file: File, stamp: Long) {
        if (decoder.isShutdown) return
        decoder.execute {
            val bitmap = Pictures.load(file)
            post {
                if (!clips.isScene(file, stamp)) return@post
                picture.setImageBitmap(bitmap)
                if (bitmap != null) pan.showPicture(bitmap.width.toFloat() / bitmap.height)
                applyTransforms()
                refresh()
                held.release()
            }
        }
    }

    /** Plays [file] in a loop instead of the main scene loop, or returns to the scene when null. */
    fun setStateLoop(file: File?) {
        // Not due yet while a one-shot action plays; freezing now would cover it.
        if (!clips.setStateLoop(file)) return
        holdFrame()
        player.stop()
        refresh()
        if (file == null && !clips.sceneIsVideo) held.release()
    }

    /** The official avatar media, used only until Muse has made a scene. */
    fun setAvatar(still: Bitmap?, clip: File?) {
        circle.setStill(still)
        if (clips.setAvatar(still != null, clip)) refresh()
    }

    /** While the avatar downloads and none is here yet, the round frame shows a waiting ring. */
    fun setLoading(on: Boolean) {
        if (clips.loading == on) return
        clips.loading = on
        refresh()
    }

    fun setActive(on: Boolean) {
        if (!clips.setActive(on)) return
        if (!on) player.stop()
        refresh()
    }

    /** Stops playback and the picture decoder for good, when the activity goes away. */
    fun release() {
        setActive(false)
        decoder.shutdown()
        scene.release()
    }

    fun setCall(call: Boolean) {
        if (clips.inCall == call) return
        clips.inCall = call
        refresh()
        // The room slides Muse over beside the captions (setRestShift); the frame itself stays put.
    }

    /** Plays a one-shot action clip Muse made, then returns to the loop. */
    fun playAction(file: File) {
        if (!clips.act(file)) return
        holdFrame()
        player.stop()
        refresh()
    }

    /** Hides the round avatar of a room without a scene, while something else shows Muse. */
    fun setFrameHidden(on: Boolean) = circle.setHidden(on)

    // Playing

    /** Shows the right layers and starts the clip that is due, unless it plays already. */
    private fun refresh() {
        val layers = clips.layers()
        backdrop.visibility = if (layers.emptyRoom) View.VISIBLE else View.GONE
        circle.show(layers.frame, layers.waiting)
        picture.visibility = if (layers.picture) View.VISIBLE else View.GONE
        video.visibility = if (layers.video) View.VISIBLE else View.INVISIBLE
        if (!clips.active) return
        val clip = clips.due()
        scene.setPicture((picture.drawable as? BitmapDrawable)?.bitmap.takeIf { layers.picture })
        val target = if (clip?.inFrame == true) circle.video else video
        if (clip != null && player.present && clip.file == player.file && target === player.view) return
        player.stop()
        if (clip == null) return
        val texture = (if (target === video && !scene.failed) scene.input else target.surfaceTexture) ?: return
        player.start(clip.file, target, texture, clip.loops)
    }

    /** GL is up, or has failed: then the clip goes on in the view itself. */
    private fun onSceneGl() {
        if (scene.failed) player.stop()
        refresh()
    }

    private inner class PlayerEvents : ClipPlayer.Events {
        override fun onSize(view: TextureView, videoW: Int, videoH: Int) = fit(view, videoW, videoH)

        override fun onShown() {
            // Clips swap almost at once: a long blend shows two poses at the same time
            // (a bag that is there and not there). A new scene still blends slowly.
            held.release(if (slowBlend) HeldFrame.SCENE_BLEND_MS else HeldFrame.CLIP_SWAP_MS)
            slowBlend = false
            retry.worked()
        }

        override fun onFinished() {
            holdFrame()
            clips.actionOver()
            player.stop()
            refresh()
            if (!clips.sceneIsVideo) held.release(HeldFrame.CLIP_SWAP_MS)
        }

        override fun onFailed(file: File, what: Int, extra: Int) {
            Log.w(TAG, "Clip error $what/$extra (${file.name}); retrying")
            player.stop()
            goOnAfterFailure()
        }

        override fun onUnplayable() {
            Log.w(TAG, "Clip cannot be opened")
            goOnAfterFailure()
        }

        /** The room's own loop is next at once after a one-shot; a loop that failed is tried again after a wait. */
        private fun goOnAfterFailure() {
            held.release()
            val wait = if (clips.actionOver()) 0L else retry.failed(SystemClock.uptimeMillis())
            postDelayed({ if (!player.present) refresh() }, wait)
        }
    }

    private fun checkPlayback() {
        if (!clips.active) return watch.rest()
        val now = SystemClock.uptimeMillis()
        if (watch.heldTooLong(held.up, now)) {
            Log.w(TAG, "Held frame stayed up; letting the clip show")
            held.release(HeldFrame.CLIP_SWAP_MS)
        }
        when (val found = watch.look(now)) {
            ClipWatch.Finding.Fine -> {}
            ClipWatch.Finding.NoPlayer -> if (clips.due() != null && retry.isOver(now)) {
                Log.w(TAG, "No player while a clip should play; starting it")
                refresh()
            }
            ClipWatch.Finding.NeverStarted -> {
                Log.w(TAG, "Clip never started (${player.file?.name}); trying again")
                startAnew()
            }
            is ClipWatch.Finding.Stopped -> {
                Log.w(TAG, "Clip stopped moving at ${found.atMs}ms (${player.file?.name}); restarting it")
                startAnew()
            }
        }
    }

    /** A one-shot that stands still is given up: played again it would stand still again, and the room with it. */
    private fun startAnew() {
        clips.actionOver()
        player.stopForNewStart()
        refresh()
    }

    /** Puts the current frame on top so a clip switch never flashes. */
    private fun holdFrame() {
        held.hold(frames.full() ?: return)
    }

    // Looking around

    private val pan = ScenePan { !hasScene }
    private val slide = SceneSlide(this, pan) { applyTransforms() }

    /** The offsets a drag may come to rest at, or null to look around freely. */
    var snapStops: (() -> List<Float>?)? by slide::snapStops
    /** Called with the offset a drag snapped to. */
    var onSnap: ((Float) -> Unit)? by slide::onSnap
    /** Called when a sideways drag starts (true) and ends (false). */
    var onDrag: ((Boolean) -> Unit)? by slide::onDrag
    /** A tap at x on the panel; without it a tap is a plain click. */
    var onTap: ((Float) -> Unit)? by slide::onTap

    // Nothing inside reacts to touch: a tap on the scene is the screen's "talk" gesture,
    // and a sideways drag looks around a scene wider than the panel.
    override fun onInterceptTouchEvent(ev: MotionEvent) = true

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(ev: MotionEvent): Boolean {
        slide.onTouch(ev)
        return true
    }

    /** Where Muse is on the panel, left and right edge in px: the middle of the scene, or the round frame. */
    fun characterSpan(): Pair<Float, Float> = if (hasScene) pan.museSpan(geo.characterHalf) else circle.span()

    /** Where the scene rests now (see [setRestShift]). */
    val restShift: Float get() = pan.rest

    /** Moves Muse over by [px] (positive: to the right) to make room, e.g. for a widget. */
    fun setRestShift(px: Float) = slide.restAt(px)

    // Fitting

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        pan.resize(w, h)
        applyTransforms()
    }

    private fun applyTransforms() {
        player.repeatSize()
        // In the empty room Muse's frame stands in the middle of the room and moves with it.
        circle.translationX = if (hasScene) 0f else pan.now
        place(backdrop, ::emptyRoomPicture)
        place(picture, ::scenePicture)
    }

    private fun place(view: ImageView, where: (Float, Float, Int, Int, Float) -> PicturePlace) {
        val d = view.drawable ?: return
        val w = d.intrinsicWidth.toFloat()
        val h = d.intrinsicHeight.toFloat()
        if (w <= 0f || h <= 0f || width == 0) return
        val at = where(w, h, width, height, pan.now)
        view.imageMatrix = Matrix().apply {
            setScale(at.scale, at.scale)
            postTranslate(at.x, at.y)
        }
    }

    /**
     * The scene fills the panel by height and can be panned sideways when wider than it;
     * the round idle clip fits inside its frame.
     */
    private fun fit(view: TextureView, videoW: Int, videoH: Int) {
        val vw = view.width.toFloat()
        val vh = view.height.toFloat()
        if (vw <= 0f || vh <= 0f || videoW <= 0 || videoH <= 0) return
        val aspect = videoW.toFloat() / videoH
        val m = Matrix()
        if (view === video) {
            scene.setVideoSize(videoW, videoH)
            val bare = pan.showVideo(aspect, vw / vh)
            coverScale(aspect, vw / vh).let { m.setScale(it.x, it.y, vw / 2f, vh / 2f) }
            m.postTranslate(pan.now, 0f)
            if (bare) post { matchEdgeColour(pan.now) }
        } else {
            insideScale(aspect, vw / vh).let { m.setScale(it.x, it.y, vw / 2f, vh / 2f) }
        }
        view.setTransform(m)
    }

    /** The side whose edge colour the background has: 1 left, -1 right, 0 neither. */
    private var edgeSide = 0

    /** Fills what a narrow scene leaves bare, when moved over, with the colour at that edge. */
    private fun matchEdgeColour(px: Float) {
        val side = if (px > 0) 1 else -1
        if (edgeSide == side || !playsVideo || video.visibility != View.VISIBLE) return
        edgeSide = side
        setBackgroundColor(frames.edgeColour(px) ?: return)
    }

    // Reading the scene

    /**
     * Average brightness of the scene, 0..1, inside a rectangle of the screen given in a
     * [spaceW]x[spaceH] space (the app's design units): by default behind the clock, the top
     * left 380x180. Null when there is no scene to read (an HTML scene, or the avatar circle).
     */
    fun cornerLuma(left: Int = 0, top: Int = 0, right: Int = 380, bottom: Int = 180, spaceW: Int = 960, spaceH: Int = 480): Float? {
        // The empty room is white all over.
        if (!hasScene) return if (width != 0 && backdrop.visibility == View.VISIBLE) 0.95f else null
        if (width == 0) return null
        return frames.luma(left, top, right, bottom, spaceW, spaceH)
    }

    /** One design unit of the cards in screen px. */
    internal val cardScale: Float get() = geo.scale

    /** Where the scene is drawn, or null while there is none (the empty room is plain white). */
    internal fun sceneBox(): SceneBox? {
        if (!hasScene || width == 0) return null
        val m = FloatArray(9)
        if (picture.visibility == View.VISIBLE && !playsVideo) {
            val d = picture.drawable ?: return null
            picture.imageMatrix.getValues(m)
            return SceneBox(m[Matrix.MTRANS_X], m[Matrix.MTRANS_Y], d.intrinsicWidth * m[Matrix.MSCALE_X], d.intrinsicHeight * m[Matrix.MSCALE_Y])
        }
        video.getTransform(null).getValues(m)
        return SceneBox(m[Matrix.MTRANS_X], m[Matrix.MTRANS_Y], video.width * m[Matrix.MSCALE_X], video.height * m[Matrix.MSCALE_Y])
    }
}
