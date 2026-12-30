package io.github.muserooms.ui

import android.Manifest
import io.github.muserooms.phone.CallFace
import io.github.muserooms.phone.Callee
import io.github.muserooms.phone.ContactList
import io.github.muserooms.phone.ContactPhotos
import io.github.muserooms.R
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.screen.fitScreenGeometry
import io.github.muserooms.screen.readScreenGeometry
import android.app.Activity
import android.app.AlertDialog
import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.view.KeyEvent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.SurfaceTexture
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextUtils
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewOutlineProvider
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import io.github.muserooms.service.Pictures
import io.github.muserooms.service.USER_LINE
import io.github.muserooms.service.ChatAction
import io.github.muserooms.service.QuickActions
import io.github.muserooms.service.ChatTargets
import io.github.muserooms.muse.protocol.CommandFailure
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import io.github.muserooms.service.AppUpdater
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import io.github.muserooms.service.CallPhase
import io.github.muserooms.service.MuseBusy
import io.github.muserooms.service.CommandPermissions
import io.github.muserooms.service.MuseRoomsRuntime
import io.github.muserooms.service.PhoneNotice
import io.github.muserooms.service.CallOut
import io.github.muserooms.service.MuseReadGate
import io.github.muserooms.service.CallSummary
import io.github.muserooms.service.MuseReads
import io.github.muserooms.service.RecordAsk
import io.github.muserooms.service.VoiceRecorder
import io.github.muserooms.service.WakeAsk
import io.github.muserooms.service.WakeWords
import io.github.muserooms.service.OwnerAsk
import io.github.muserooms.service.PhoneCaller
import io.github.muserooms.service.PhoneNotices
import io.github.muserooms.service.MuseRoomsService
import io.github.muserooms.service.MuseRoomsUiState
import io.github.muserooms.service.Sensors
import io.github.muserooms.service.RoomControls
import io.github.muserooms.service.SpaceControls
import io.github.muserooms.service.Widget
import io.github.muserooms.service.WidgetControls
import io.github.muserooms.service.WidgetHosts
import io.github.muserooms.service.BluetoothMusic
import io.github.muserooms.service.BluetoothMusicModel
import io.github.muserooms.service.RoomCue
import io.github.muserooms.service.SceneKind
import io.github.muserooms.service.ErrorSeverity
import io.github.muserooms.service.MediaAccessService
import io.github.muserooms.service.ScreenStage
import io.github.muserooms.muse.protocol.AvatarAssets
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.muse.wakeword.WakeSensitivity
import io.github.muserooms.voice.VoiceEnrollment
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.sin

/** The tint over a widget card's frosted glass; the page's own background goes over it. */
private const val WIDGET_GLASS_TINT = 0x33101624

class MainActivity : Activity() {
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var clockJob: Job? = null

    private lateinit var rootFrame: FrameLayout
    private var commandBanner: TextView? = null
    /** On top of everything, in design units: holds [commandBanner]. Takes no touches itself. */
    private lateinit var bannerLayer: FrameLayout
    private lateinit var perimeterView: PerimeterFrameView
    private lateinit var dimScrimView: View
    /** Over the room while resting: dims it right down, or a little over a sleeping clip. */
    private lateinit var restShade: View

    private lateinit var standbyContainer: FrameLayout
    private lateinit var suspendedPanel: FrameLayout
    private lateinit var suspendedBackdrop: View
    private lateinit var suspendedTitle: TextView
    private lateinit var suspendedHint: TextView
    private var sleepLook = false
    private lateinit var suspendedTip: LinearLayout
    // The tip: the whole screen greys over and the words fade in, then it all fades away.
    private val hideSuspendedTip = Runnable { suspendedTip.animate().alpha(0f).setDuration(700L).start() }
    private lateinit var callContainer: FrameLayout
    private lateinit var setupContainer: FrameLayout
    private lateinit var settingsOverlay: FrameLayout
    private lateinit var musePanel: MuseWebPanel
    private lateinit var callGlass: FrameLayout
    private lateinit var museMark: ImageView
    private var markState = ""
    private var markPulse: android.animation.ValueAnimator? = null
    /** A sweep left to run off its last pass; cancelled when the mark changes again. */
    private var markTrail: android.animation.ValueAnimator? = null

    private var markShown = false
    private var lastMuted: Boolean? = null
    private val markRecheck = Runnable { updateMuseMark(MuseRoomsRuntime.state.value, markShown) }

    /**
     * Online: Muse blue. At work (thinking or waking in a call, or using this device's
     * commands): a light band sweeps across the bars. Offline or reconnecting: faint grey,
     * breathing slowly while it tries. Suspended: solid white, still. Hidden in setup and
     * over muse.ai.
     */
    private fun updateMuseMark(st: MuseRoomsUiState, shown: Boolean) {
        markShown = shown
        museMark.visibility = if (shown) View.VISIBLE else View.GONE
        val busy = st.callPhase == CallPhase.THINKING || st.callPhase == CallPhase.CONNECTING ||
            st.callPhase == CallPhase.WAKING_VM || MuseBusy.active()
        val state = when {
            st.suspendedVmId != null || (st.linkResting && !st.linkConnected) -> "suspended"
            // Grey: moving while it is still trying (the network is up), still when Wi-Fi is away.
            !st.linkConnected -> if (st.linkConnecting) "connecting" else "offline"
            // Resting comes first: a short press after the long press (mic off) puts Muse to sleep.
            st.resting -> "resting"
            st.hardwareMicMuted && st.micMuteQuiet -> "muted-quiet"
            st.hardwareMicMuted -> "muted"
            busy && shown -> "working"
            st.callPhase == CallPhase.LISTENING && shown -> "listening"
            else -> "online"
        }
        museMark.removeCallbacks(markRecheck)
        if (state == "working" && MuseBusy.active()) {
            museMark.postDelayed(markRecheck, MuseBusy.HOLD_MS - (SystemClock.elapsedRealtime() - MuseBusy.at.value) + 50L)
        }
        if (state == markState) return
        val wasWorking = markState == "working"
        markState = state
        markTrail?.cancel()
        markTrail = null
        if (wasWorking && (state == "online" || state == "listening")) {
            // Let the band run off the end rather than cut it mid-sweep.
            markPulse?.let { pulse ->
                pulse.repeatCount = 0
                markTrail = pulse
                pulse.addListener(object : android.animation.AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) {
                        if (markTrail !== animation) return
                        markTrail = null
                        if (markState == "online") museMark.setImageBitmap(markBitmap(MUSE_BLUE, true))
                        if (markState == "listening") drawMarkLevel(0)
                    }
                })
                markPulse = null
                return
            }
        }
        markPulse?.cancel()
        markPulse = null
        museMark.animate().cancel()
        when (state) {
            "online" -> {
                museMark.setImageBitmap(markBitmap(MUSE_BLUE, true))
                museMark.animate().alpha(1f).setDuration(600L).start()
            }
            "listening" -> {
                markLevel = 0f
                museMark.animate().alpha(1f).setDuration(300L).start()
                drawMarkLevel(0)
            }
            "working" -> {
                museMark.animate().alpha(1f).setDuration(300L).start()
                markPulse = sweepAnimator(sweepFrames(MUSE_BLUE, MARK_GLOW), MARK_SWEEP_MS,
                    android.view.animation.LinearInterpolator())
            }
            "muted" -> {
                museMark.setImageBitmap(markBitmap(MARK_MUTED, true).also { slash(it, MARK_MUTED) })
                museMark.animate().alpha(1f).setDuration(300L).start()
            }
            "muted-quiet" -> {
                // The red light is off on purpose; the mark says it quietly.
                museMark.setImageBitmap(markBitmap(MARK_QUIET, true).also { slash(it, MARK_QUIET) })
                museMark.animate().alpha(0.8f).setDuration(300L).start()
            }
            "resting" -> {
                museMark.setImageBitmap(markBitmap(Color.WHITE, true))
                museMark.animate().alpha(0.45f).setDuration(600L).start()
            }
            "suspended" -> {
                museMark.setImageBitmap(markBitmap(Color.WHITE, true))
                museMark.animate().alpha(1f).setDuration(600L).start()
            }
            "connecting" -> {
                // Grey with a light band running across it, as "working" does in blue: on its way.
                museMark.animate().alpha(1f).setDuration(300L).start()
                markPulse = sweepAnimator(sweepFrames(MARK_GREY, MARK_GREY_GLOW), MARK_CONNECT_SWEEP_MS,
                    android.view.animation.LinearInterpolator())
            }
            else -> {
                // Grey, not white: it must read on a light room as well as a dark one. Still: nothing
                // to try until Wi-Fi is back.
                museMark.setImageBitmap(markBitmap(MARK_GREY, true))
                museMark.animate().alpha(0.7f).setDuration(600L).start()
            }
        }
    }

    /** The mark's five bars (ic_wave), each tinted by its own colour, with the same soft shadow. */
    /** The mark's own shape (ic_wave, whatever art the build carries) as a 44 px mask. */
    private val markMask: Bitmap by lazy {
        Bitmap.createBitmap(44, 44, Bitmap.Config.ARGB_8888).also { m ->
            getDrawable(R.drawable.ic_wave)!!.mutate().apply {
                setTint(Color.WHITE)
                setBounds(0, 0, 44, 44)
                draw(Canvas(m))
            }
        }
    }
    private val markHaloOffset = IntArray(2)
    private val markHalo: Bitmap by lazy {
        val blur = android.graphics.Paint().apply {
            maskFilter = android.graphics.BlurMaskFilter(4f, android.graphics.BlurMaskFilter.Blur.NORMAL)
        }
        markMask.extractAlpha(blur, markHaloOffset)
    }
    private val markFill by lazy { Bitmap.createBitmap(44, 44, Bitmap.Config.ARGB_8888) }

    /** The mark in one colour, 56 px with room around it; the soft shadow lets it read on light rooms. */
    private fun markBitmap(color: Int, shadow: Boolean): Bitmap =
        Bitmap.createBitmap(56, 56, Bitmap.Config.ARGB_8888).also {
            drawMark(it, shadow, android.graphics.LinearGradient(0f, 0f, 0f, 44f, color, color, android.graphics.Shader.TileMode.CLAMP))
        }

    /** Draws the mark's shape filled by [fill] (in its 44 px box) into a 56 px frame. */
    private fun drawMark(out: Bitmap, shadow: Boolean, fill: android.graphics.Shader) {
        out.eraseColor(Color.TRANSPARENT)
        val canvas = Canvas(out)
        if (shadow) {
            canvas.drawBitmap(markHalo, 6f + markHaloOffset[0], 7f + markHaloOffset[1],
                android.graphics.Paint().apply { color = 0x73000000 })
        }
        markFill.eraseColor(Color.TRANSPARENT)
        val fc = Canvas(markFill)
        fc.drawBitmap(markMask, 0f, 0f, null)
        fc.drawRect(0f, 0f, 44f, 44f, android.graphics.Paint().apply {
            shader = fill
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN)
        })
        canvas.drawBitmap(markFill, 6f, 6f, null)
    }

    /** A muted mark: a diagonal stroke across it, cut clear of the mark so it reads. */
    private fun slash(out: Bitmap, color: Int) {
        val c = Canvas(out)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            style = android.graphics.Paint.Style.STROKE
            strokeCap = android.graphics.Paint.Cap.ROUND
            strokeWidth = 9f
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
        }
        c.drawLine(12f, 10f, 46f, 46f, p)
        p.xfermode = null
        p.strokeWidth = 4.5f
        p.color = color
        p.setShadowLayer(3f, 0f, 1f, 0x73000000)
        c.drawLine(12f, 10f, 46f, 46f, p)
    }

    private fun blend(a: Int, b: Int, w: Float): Int {
        fun ch(shift: Int) = ((a shr shift and 0xFF) * (1 - w) + (b shr shift and 0xFF) * w).toInt() shl shift
        return (0xFF shl 24) or ch(16) or ch(8) or ch(0)
    }

    private var markLevel = 0f
    private val markLevelFrame by lazy { Bitmap.createBitmap(56, 56, Bitmap.Config.ARGB_8888) }

    /** While listening, the mark fills with light from the bottom as the room gets louder. */
    private fun drawMarkLevel(micRms: Int) {
        val norm = (micRms / 1800f).coerceIn(0f, 1f)
        // Rise fast, fall slowly, so speech reads as one movement rather than flicker.
        markLevel = if (norm > markLevel) markLevel * 0.4f + norm * 0.6f else markLevel * 0.82f + norm * 0.18f
        val t = SystemClock.uptimeMillis() / 1000.0
        // The light colour fills the mark from the bottom up to the level, its edge rippling a little.
        val wave = (0.04 * kotlin.math.sin(t * 8.0)).toFloat()
        val edge = 5f
        // At silence the edge sits just below the mark, so it shows plain blue.
        val top = (54f * (1f - (markLevel + if (markLevel > 0.05f) wave else 0f)) - edge).coerceIn(-edge, 44f + edge)
        drawMark(markLevelFrame, true, android.graphics.LinearGradient(0f, top - edge, 0f, top + edge,
            MUSE_BLUE, MARK_GLOW, android.graphics.Shader.TileMode.CLAMP))
        museMark.setImageBitmap(markLevelFrame)
        museMark.invalidate()
    }

    /** One frame of the working sweep: a light band crosses the mark left to right, t from 0 to 1. */
    /**
     * The sweep drawn once into [MARK_SWEEP_FRAMES] frames per colour: the animation only picks a
     * frame. Drawing each frame afresh made new shaders and paints 60 times a second, and the
     * garbage collector's pauses showed as stutter on this 1 GB device.
     */
    private val sweepCache = HashMap<Int, Array<Bitmap>>()

    private fun sweepFrames(base: Int, glow: Int): Array<Bitmap> = sweepCache.getOrPut(base) {
        Array(MARK_SWEEP_FRAMES) { i ->
            Bitmap.createBitmap(56, 56, Bitmap.Config.ARGB_8888).also {
                drawMarkSweep(it, i / MARK_SWEEP_FRAMES.toFloat(), base, glow)
            }
        }
    }

    private fun sweepAnimator(
        frames: Array<Bitmap>,
        ms: Long,
        easing: android.animation.TimeInterpolator,
    ): android.animation.ValueAnimator {
        var shown = -1
        return android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = ms
            repeatCount = android.animation.ValueAnimator.INFINITE
            interpolator = easing
            addUpdateListener {
                val i = ((it.animatedValue as Float) * frames.size).toInt().coerceIn(0, frames.size - 1)
                if (i != shown) {
                    shown = i
                    museMark.setImageBitmap(frames[i])
                }
            }
            start()
        }
    }

    private fun drawMarkSweep(out: Bitmap, t: Float, base: Int = MUSE_BLUE, glow: Int = MARK_GLOW) {
        // The band is diagonal and 28 px wide: it starts wholly before the mark's top-left corner and
        // ends wholly past its bottom-right one, so the loop's last and first frames are the plain
        // mark and the restart does not show.
        val cx = MARK_SWEEP_FROM + t * (MARK_SWEEP_TO - MARK_SWEEP_FROM)
        drawMark(out, true, android.graphics.LinearGradient(cx - 14f, 6f, cx + 14f, 38f,
            intArrayOf(base, glow, base), floatArrayOf(0f, 0.5f, 1f),
            android.graphics.Shader.TileMode.CLAMP))
    }

    private lateinit var widgetCard: FrameLayout
    private var widgetWeb: android.webkit.WebView? = null
    private lateinit var widgetImage: ImageView
    private lateinit var stackDots: LinearLayout
    /** The widget picked by flipping the stack, until the owner leaves it for a while. */
    private var stackPick: String? = null
    private var widgetShown: Widget? = null

    private lateinit var micState: TextView
    private lateinit var talk: TextView
    private lateinit var room: RoomView
    private val fadeTargets = HashMap<View, Boolean>()
    private var chromeDrift = 0
    private var lastScenePhase = ""
    /** Whether [layoutChrome] has placed the clock once. */
    private var chromeLaidOut = false

    /** Which side the clock, date and widget are on, and whether a full-column widget hides the clock. */
    private var chromeRight = false
    private var chromeFull = false

    /**
     * Lays out the home screen chrome. With [right] the whole of it mirrors: clock, date and
     * widget on the right, the buttons on the left, so a widget can sit on either side of Muse.
     */
    private fun layoutChrome(right: Boolean = chromeRight, full: Boolean = chromeFull) {
        if (chromeLaidOut && chromeRight == right && chromeFull == full) return
        chromeLaidOut = true
        chromeRight = right
        chromeFull = full
        fun View.at(x: Int, y: Int, w: Int, h: Int) {
            layoutParams = (layoutParams as FrameLayout.LayoutParams).apply {
                leftMargin = if (right) geo.designW - x - w else x; topMargin = y; width = w; height = h
            }
        }
        val lead = if (right) Gravity.END else Gravity.START
        val trail = if (right) Gravity.START else Gravity.END
        clockTextView.gravity = lead or Gravity.CENTER_VERTICAL
        dateTextView.gravity = lead or Gravity.CENTER_VERTICAL
        micState.gravity = trail or Gravity.CENTER_VERTICAL
        // The Muse mark always holds the top left, so on the left the clock starts after it.
        val inset = if (right) 0 else ScreenGeometry.MARK_ROOM + CLOCK_AFTER_MARK
        val start = 30 + inset
        val width = clock.width(geo, start, widgetCardShown)
        clockTextView.apply {
            setTextSize(TypedValue.COMPLEX_UNIT_PX, clock.size.toFloat())
            textScaleX = 1f
            // Reserve the widest digits so the time never wraps or changes width as it ticks.
            val sample = if (clock.seconds) "88:88:88" else "88:88"
            textScaleX = minOf(1f, (width - 4) / paint.measureText(sample))
            at(start, clock.top, width, clock.height)
        }
        dateInline = null
        placeDate(animate = false)
        // At the trailing side, measured from the far edge (600 at 960).
        micState.at(geo.designW - 360, 82, 320, 40)

        // A full-column widget takes the clock's place.
        // Bottom on the call card's bottom edge, so in a call the two line up without the widget moving.
        geo.widgetBox(full).let { widgetCard.at(it.x, it.y, it.w, it.h) }
        applyClockVisibility()
    }

    /** Only the standard minute clock leaves room for the date beside it above a widget. */
    private var dateInline: Boolean? = null

    private fun placeDate(animate: Boolean = true) {
        if (!::dateTextView.isInitialized) return
        val inline = widgetCardShown && !clock.large && !clock.seconds
        if (dateInline == inline) return
        val moved = dateInline != null && dateInline != inline
        dateInline = inline
        val right = chromeRight
        val inset = if (right) 0 else ScreenGeometry.MARK_ROOM + CLOCK_AFTER_MARK
        fun apply() {
            val lp = dateTextView.layoutParams as FrameLayout.LayoutParams
            if (!inline) {
                lp.width = clock.width(geo, 34 + inset, widgetCardShown)
                lp.leftMargin = if (right) geo.designW - (34 + inset) - lp.width else 34 + inset
                lp.topMargin = clock.dateTop; lp.height = DATE_H
                dateTextView.gravity = (if (right) Gravity.END else Gravity.START) or Gravity.CENTER_VERTICAL
            } else {
                // On the time's baseline, its end on the widget card's inner edge.
                val cm = clockTextView.paint.fontMetrics
                val dm = dateTextView.paint.fontMetrics
                val clockBase = 16 + (70 - (cm.descent - cm.ascent)) / 2f - cm.ascent
                // Not the fonts' baselines but a flat-bottomed digit's drawn bottom (round ones dip below the
                // line), so the two sit on one line to the pixel, in any language.
                val digits = "1"
                val cb = android.graphics.Rect().also { clockTextView.paint.getTextBounds(digits, 0, digits.length, it) }
                val db = android.graphics.Rect().also { dateTextView.paint.getTextBounds(digits, 0, digits.length, it) }
                val dateBase = clockBase + cb.bottom - db.bottom
                val h = DATE_H
                val dateTop = dateBase - ((h - (dm.descent - dm.ascent)) / 2f - dm.ascent)
                val edge = geo.leftPaneX + geo.paneW
                lp.width = edge - (30 + inset) - kotlin.math.ceil(clockTextView.paint.measureText("88:88")).toInt() - 12
                lp.leftMargin = if (right) geo.designW - edge else edge - lp.width
                lp.topMargin = kotlin.math.round(dateTop).toInt(); lp.height = h
                dateTextView.gravity = (if (right) Gravity.START else Gravity.END) or Gravity.CENTER_VERTICAL
                // Then, once both are laid out, close whatever is left between the drawn lines.
                val dip = cb.bottom - db.bottom
                dateTextView.post {
                    if (dateInline != true) return@post
                    val gap = (clockTextView.top + clockTextView.baseline + dip) - (dateTextView.top + dateTextView.baseline)
                    if (gap != 0) {
                        (dateTextView.layoutParams as FrameLayout.LayoutParams).topMargin += gap
                        dateTextView.requestLayout()
                    }
                }
            }
            dateTextView.layoutParams = lp
            fitDate()
        }
        // While the clock is away (a drag, the talk card, a move) the date only changes place, once it
        // has faded out: moved while still fading, it would show at the new place for a moment.
        if (!animate || !moved || homeDragging || chromeMoving || talkLook || clockTextView.alpha < 1f) {
            if (!moved || dateTextView.alpha <= 0.01f) apply()
            else dateTextView.postDelayed({ if (dateInline == inline) apply() }, DATE_FADE_WAIT_MS)
            return
        }
        // Time and date go out and come back together: never one before the other.
        val pair = listOf(clockTextView, dateTextView)
        pair.forEach { it.animate().cancel(); it.animate().alpha(0f).setDuration(140L).setStartDelay(0L).withEndAction(null).start() }
        clockTextView.postDelayed({
            if (dateInline == inline) apply()
            if (!homeDragging && !talkLook) pair.forEach { it.animate().alpha(1f).setDuration(260L).setStartDelay(0L).start() }
        }, 150L)
    }

    /** The clock steps aside for a full widget, for the talk card where Muse stands under it, and for notices. */
    private fun applyClockVisibility() {
        val clockShown = if (!clock.enabled || chromeFull || talkLook || noticesUp || ringShown) View.INVISIBLE else View.VISIBLE
        clockTextView.visibility = clockShown
        dateTextView.visibility = clockShown
    }

    /** Moves the chrome to the other side with a quick fade out and back in. */
    private fun moveChrome(right: Boolean, full: Boolean) {
        if (chromeRight == right && chromeFull == full) return
        if (chromeMoving) return
        chromeMoving = true
        val views = listOf(clockTextView, dateTextView, micState)
        // Out where it was, then in where it goes: never a slide across the scene.
        views.forEach { it.animate().cancel(); it.animate().alpha(0f).setDuration(320L).start() }
        clockTextView.postDelayed({
            chromeMoving = false
            // Read the wish again: a widget may have come or gone during the fade.
            layoutChrome(widgetShown?.right ?: right, widgetShown?.full ?: full)
            views.forEach { it.animate().alpha(1f).setDuration(480L).start() }
        }, 360L)
    }
    private var chromeMoving = false

    private var darkInk = false
    private var inkAnim: android.animation.ValueAnimator? = null

    /**
     * Over a bright part of the scene the clock turns a deep ink with a faint white halo;
     * over a dark part it is white with a soft shadow. No panel behind it, as on a phone's
     * lock screen. Re-read every few seconds, with a margin so it does not flicker.
     */
    private fun updateChromeInk() {
        if (!clock.enabled || callEngaged) return
        if (!chromeLaidOut || standbyContainer.visibility != View.VISIBLE) return
        // A new room behind: decide afresh every second for a few seconds (its first frames may
        // still be coming), from that room alone, not from the colour the last room left.
        val key = room.sceneKey
        val nowMs = SystemClock.elapsedRealtime()
        if (key != inkSceneKey) { inkSceneKey = key; inkFreshUntil = nowMs + 3_000L }
        val fresh = nowMs < inkFreshUntil
        if (!fresh && System.currentTimeMillis() / 1000 % 3 != 0L) return
        // Read the scene where the clock stands now.
        val luma = when {
            chromeRight -> room.cornerLuma(geo.designW - 380, 0, geo.designW, 180, geo.designW, geo.designH)
            else -> room.cornerLuma(spaceW = geo.designW, spaceH = geo.designH)
        } ?: return setChromeInk(dark = false)
        // Deep ink only on a really bright wall (like the empty white room); white reads well elsewhere.
        setChromeInk(dark = chromeInkDark(luma, fresh, darkInk))
    }
    private var inkSceneKey = Long.MIN_VALUE
    private var inkFreshUntil = 0L

    private fun setChromeInk(dark: Boolean) {
        if (darkInk == dark) return
        darkInk = dark
        val ink = 0xFF262A33.toInt()
        val from = if (dark) 0f else 1f
        inkAnim?.cancel()
        inkAnim = android.animation.ValueAnimator.ofFloat(from, 1f - from).apply {
            duration = 900
            interpolator = android.view.animation.AccelerateDecelerateInterpolator()
            val eval = android.animation.ArgbEvaluator()
            addUpdateListener {
                val t = it.animatedValue as Float
                val text = eval.evaluate(t, Color.WHITE, ink) as Int
                // A close, strong edge in the opposite colour, so the time reads on any part of a room.
                val halo = eval.evaluate(t, CLOCK_SHADOW, CLOCK_HALO) as Int
                for (v in listOf(clockTextView, dateTextView)) {
                    v.setTextColor(text)
                    v.setShadowLayer(8f, 0f, 1f * (1f - t), halo)
                }
            }
            start()
        }
    }
    private lateinit var clockTextView: TextView
    /** Month, day and weekday, in the order and words of the device's language. */
    private val dateFormat by lazy {
        val locale = resources.configuration.locales[0]
        DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "MMMdEEEE"), locale)
    }
    private lateinit var dateTextView: TextView

    private lateinit var callHeaderText: TextView
    private lateinit var callLiveVideoView: TextureView
    private lateinit var callLiveVideoCover: View
    private lateinit var callAvatarImage: ImageView
    private lateinit var callBodyFrame: FrameLayout
    private lateinit var stageVisualizer: StageVisualizerView
    private lateinit var captionScrollView: ScrollView
    private lateinit var captionTextView: TextView
    private lateinit var jumpLatestBtn: TextView

    private var loadedStillKey: String? = null
    private var loadedStillBitmap: Bitmap? = null
    private var resumed = false
    private var callLiveSurface: Surface? = null
    private var lastLiveVideoW: Int = 0
    private var lastLiveVideoH: Int = 0

    private lateinit var setupStepHeader: TextView
    private lateinit var setupCloseBtn: TextView
    private lateinit var setupTitle: TextView
    private lateinit var setupStatus: TextView
    private lateinit var setupPrimaryBtn: TextView
    private lateinit var setupSecondaryBtn: TextView
    private lateinit var setupHelpTitle: TextView
    private lateinit var setupHelp: TextView

    private lateinit var tokenStatus: TextView
    private lateinit var pairStatus: TextView
    private lateinit var chatButton: TextView
    private lateinit var phoneButton: TextView
    private lateinit var phoneRequiredSwitch: android.widget.Switch
    private lateinit var phoneAutoSwitch: android.widget.Switch
    private lateinit var recordCallsSwitch: android.widget.Switch
    private lateinit var sensorLogSwitch: android.widget.Switch
    private lateinit var quickSwitch: android.widget.Switch
    private lateinit var updateStatus: TextView
    private lateinit var updateButton: TextView
    private lateinit var checkButton: TextView
    private lateinit var autoUpdateButton: TextView
    private lateinit var autoRepeatButton: TextView
    private var updateRow: View? = null
    private var settingsScroll: ScrollView? = null
    /** Shows one group of the settings, by its place down the left. */
    private var settingsSelect: ((Int) -> Unit)? = null
    /** The "This device" group, where the update row is. */
    private var settingsDevicePage = 0
    private var chatDialog: AlertDialog? = null
    private lateinit var modeChoice: SegmentedChoice
    private var renderWakeWord: (WakeWords.State) -> Unit = {}
    private lateinit var sensitivityChoice: SegmentedChoice

    private var userScrolledUp = false
    private var lastAutoScrollResetJob: Job? = null
    private var lastRenderedTranscript = ""

    /**
     * This screen's sizes. Everything but the scene and muse.ai is laid out in design units
     * (960x480 or larger, see [ScreenGeometry]) and scaled to the screen; on a 960x480 screen
     * a design unit is a pixel.
     */
    private lateinit var geo: ScreenGeometry
    /** How far Muse moves right on the scene while a widget shows, in screen px (230 at 960x480). */
    private val widgetShiftPx: Float get() = geo.widgetShiftPx
    /** How far Muse moves left in a voice call: to the middle of the left pane (x 22-470 at 960x480). */
    private val callShiftPx: Float get() = geo.callShiftPx
    /**
     * The frosted card behind the conversation: the right of two equal panes, 22 units from the
     * outer edges with a 20-unit gap on the centre line, so the call reads balanced (490, 22,
     * 448x436 at 960x480).
     */
    private val glassX: Int get() = geo.glass.x
    private val glassY: Int get() = geo.glass.y
    private val glassW: Int get() = geo.glass.w
    private val glassH: Int get() = geo.glass.h
    /** A widget mirrors the call card: as wide, 22 units from its edge, bottoms on one line (see [ScreenGeometry.widgetBox]). */
    private val widgetX: Int get() = geo.leftPaneX

    companion object {
        private const val SUSPENDED_TIP_MS = 5_000L
        /** How quickly the captions catch up with a new line (about 90% in 2.3 of these). */
        private const val CAPTION_FOLLOW_TAU_MS = 90f
        /** Height of the soft fades that show there are more captions above or below: about a line and a half. */
        private const val CAPTION_FADE_PX = 72
        /** Blank space under the newest line when it is at rest. */
        private const val CAPTION_REST_PX = 42
        private const val CAPTION_TOP_INSET_PX = 18
        /** This close to the end counts as showing the newest line. */
        private const val CAPTION_AT_LATEST_PX = 12
        private const val CALL_HEADER_ALPHA = 0.62f
        private const val VOLUME_HUD_W = 300
        private const val VOLUME_HUD_MS = 1_600L
        /** How long a side the owner tapped stays in view untouched. */
        private const val SIDE_LOOK_MS = 60_000L
        private const val MEMO_NAME = "memo"
        /** The dark edge under the white clock, and the light one around the deep ink clock. */
        private const val CLOCK_SHADOW = 0xCC000000.toInt()
        private const val CLOCK_HALO = 0xF2FFFFFF.toInt()
        /** The how-to card shown before any widget exists; "#" keeps it apart from Muse's names. */
        private const val HOWTO_NAME = "#how_to"
        private val HOWTO_PAGE = """<!doctype html><meta charset="utf-8">
<style>
html,body{margin:0;width:100%;height:100%;overflow:hidden}
body{background:rgba(20,28,48,.2);color:#fff;font-family:sans-serif;text-shadow:0 1px 3px rgba(0,0,0,.35);
  box-sizing:border-box;padding:24px 26px;display:flex;flex-direction:column;justify-content:center}
h1{font-size:26px;margin:0 0 8px;font-weight:700}
p{font-size:19px;line-height:1.45;margin:0 0 14px;opacity:.85}
.ex{font-size:20px;line-height:1.3;margin:0 0 8px;padding:9px 14px;border-radius:14px;background:rgba(255,255,255,.14)}
</style>
<h1>{{TITLE}}</h1>
<p>{{LEAD}}</p>
<div class="ex">{{EX1}}</div>
<div class="ex">{{EX2}}</div>"""
        /** The now-playing card's name in the stack; widget names Muse gives cannot hold "#". */
        private const val NOW_PLAYING_NAME = "#now_playing"
        /** One playlist row on the now-playing card, in design units. */
        private const val NP_ROW_H = 32
        /** The settings: the column of groups and where the rows begin. */
        private const val SETTINGS_RAIL_W = 216
        private const val SETTINGS_TAB_H = 56
        private const val SETTINGS_PANE_X = 264
        private const val CALL_MUSIC_CARD_MS = 8_000L
        /** After a touch on it: time to read the playlist or press again. */
        private const val CALL_MUSIC_TOUCHED_MS = 20_000L
        /** How long the card keeps the last title while the phone sends none (between tracks). */
        private const val NP_TITLE_GAP_MS = 3_000L
        /** How often the card, due to go during a call, looks again whether the call is over. */
        private const val NP_CALL_WAIT_MS = 3_000L
        private const val NP_BAR_H = 6
        private const val NP_FADE_OUT_MS = 140L
        private const val NP_FADE_IN_MS = 220L
        private val MEMO_PAGE = """<!doctype html><meta charset="utf-8">
<style>
html,body{margin:0;width:100%;height:100%;overflow:hidden}
body{background:rgba(20,28,48,.2);color:#fff;font-family:sans-serif;text-shadow:0 1px 3px rgba(0,0,0,.4);
  display:flex;align-items:center;box-sizing:border-box;padding:22px 26px}
#t{font-size:30px;line-height:1.45;word-break:break-word}
</style>
<div id="t">{{TEXT}}</div>
<script>
var t=document.getElementById('t'),s=30;
while(s>16&&t.scrollHeight>document.body.clientHeight-44){s-=1;t.style.fontSize=s+'px';}
</script>"""
        /** How long a call waits before opening the card, for an end word to close it first. */
        private const val ENGAGE_DELAY_MS = 800L
        /** The conversation card slides this far in from the right as a call starts. */
        private const val CARD_SLIDE_PX = 140
        private const val CARD_SLIDE_MS = 600L
        // The widget card moves as the talk card does, so the two sides of a swipe match.
        /** The corners of every glass card: they stand side by side. */
        private const val CARD_RADIUS = 22f
        /** Bars that come and go change the window for a moment. */
        private const val FIT_SCREEN_MS = 700L
        private const val NOTICE_MAX_W = 840
        private const val SIDE_CARD_SHIFT_PX = 60f
        private const val SIDE_CARD_IN_DELAY_MS = 120L
        private const val SIDE_CARD_IN_MS = 520L
        private const val RING_GONE_MS = 800L
        private const val SIDE_CARD_OUT_MS = 320L
        /** The date under or beside the time: one size everywhere. */
        private const val DATE_SIZE = 22
        /** A little more room between the Muse mark and the time than [ScreenGeometry.MARK_ROOM] keeps. */
        private const val CLOCK_AFTER_MARK = 8
        private const val DATE_H = 32
        /** Longer than the clock's fade out (160 ms) when a drag starts. */
        private const val DATE_FADE_WAIT_MS = 200L
        /** iPhone notices: where the first stands, their height and the space between two. */
        private const val NOTICE_TOP = 16
        private const val NOTICE_H = 72
        private const val NOTICE_GAP = 8
        /** How long Muse's music loop rides out the phone's music stopping (a notification's sound). */
        private const val MUSIC_LOOP_GRACE_MS = 4000L
        /** One row's move: the stack scrolling, a card coming in or going out. */
        private const val NOTICE_MOVE_MS = 460L
        /** The scene's pan takes 1.1 s, most of it at the start: the first card comes in as it settles. */
        private const val NOTICE_PAN_WAIT_MS = 450L
        /** Quick off the mark and a long, soft settle (Material's emphasized decelerate). */
        private val NOTICE_EASE = android.view.animation.PathInterpolator(0.05f, 0.7f, 0.1f, 1f)
        private const val NOTICE_GLASS_TINT = 0xA0141822.toInt()
        private const val NOTICE_ICON = "notice-icon"
        private const val NOTICE_LETTER = "notice-letter"
        private const val NOTICE_DRAGGING = "notice-dragging"
        private val NOTICE_COLORS = intArrayOf(
            0xFF34A853.toInt(), 0xFF1A6EF0.toInt(), 0xFFE8453C.toInt(), 0xFFF29900.toInt(),
            0xFF8E44AD.toInt(), 0xFF00897B.toInt(), 0xFF5C6BC0.toInt(), 0xFFD81B60.toInt(),
        )
        /** Muse's brand blue, as on muse.ai; it reads on bright and dark scenes alike. */
        private const val MUSE_BLUE = 0xFF1A6EF0.toInt()
        /** Setup screens with a number: token, pairing, passcode. The done screen comes after them. */
        private const val SETUP_STEPS = 3
        /**
         * The setup version each numbered screen came in (token, pairing, passcode). When an update
         * adds a screen, give it the next number and raise [SETUP_VERSION]: devices set up before
         * then see only the new screens, once, after the update.
         */
        private val SETUP_STEP_SINCE = intArrayOf(1, 1, 2)
        private const val SETUP_VERSION = 2
        /** Widget pages live under this made-up domain, one host per widget; it never reaches the network. */
        private const val WIDGET_DOMAIN = "widget.local"
        /**
         * Removes WebRTC from a widget page before its code runs, and from every frame it makes:
         * adding nodes, or reaching into a frame, runs the same script inside each new frame first.
         */
        private const val NO_WEBRTC_JS = """(function f(){
var names=['RTCPeerConnection','webkitRTCPeerConnection','RTCDataChannel','RTCIceCandidate','RTCSessionDescription','RTCRtpSender','RTCRtpReceiver','RTCRtpTransceiver','RTCDtlsTransport','RTCIceTransport','RTCSctpTransport','RTCCertificate','RTCDTMFSender','RTCPeerConnectionIceEvent','RTCTrackEvent','RTCDataChannelEvent'];
names.forEach(function(n){try{Object.defineProperty(window,n,{value:undefined,writable:false,configurable:false})}catch(e){}});
if(window.__noRtc)return;
Object.defineProperty(window,'__noRtc',{value:1});
var src='('+f+')()';
function fix(w){try{if(w&&!w.__noRtc)w.eval(src)}catch(e){}}
function sweep(){var l=document.querySelectorAll('iframe,frame,object,embed');for(var i=0;i<l.length;i++)fix(l[i].contentWindow);for(var j=0;j<window.length;j++)fix(window[j])}
function wrap(o,k){var d=o&&Object.getOwnPropertyDescriptor(o,k);if(!d)return;
if(typeof d.value=='function'){var fn=d.value;o[k]=function(){var r=fn.apply(this,arguments);sweep();return r}}
else if(d.set){Object.defineProperty(o,k,{get:d.get,set:function(v){d.set.call(this,v);sweep()},configurable:true})}}
[[Node.prototype,['appendChild','insertBefore','replaceChild']],
[Element.prototype,['append','prepend','after','before','replaceWith','replaceChildren','insertAdjacentElement','insertAdjacentHTML','innerHTML','outerHTML','setHTMLUnsafe']],
[Document.prototype,['write','writeln','append','prepend','replaceChildren']],
[DocumentFragment.prototype,['append','prepend','replaceChildren']],
[window.ShadowRoot&&ShadowRoot.prototype,['innerHTML','setHTMLUnsafe']]].forEach(function(p){p[1].forEach(function(k){wrap(p[0],k)})});
[window.HTMLIFrameElement,window.HTMLFrameElement,window.HTMLObjectElement].forEach(function(C){if(!C)return;
['contentWindow','contentDocument'].forEach(function(k){var d=Object.getOwnPropertyDescriptor(C.prototype,k);if(!d||!d.get)return;
Object.defineProperty(C.prototype,k,{get:function(){var v=d.get.call(this);fix(k=='contentWindow'?v:(v&&v.defaultView));return v},configurable:true})})});
new MutationObserver(sweep).observe(document,{childList:true,subtree:true});
})();"""
        /** The light end of the working sweep on the mark. */
        private const val MARK_GLOW = 0xFF9BE3FF.toInt()
        private const val MARK_SWEEP_MS = 1800L
        /** Band centre (x, in the 44 px box) where it has not yet touched the mark and where it has left it. */
        private const val MARK_SWEEP_FROM = -60f
        private const val MARK_SWEEP_TO = 104f
        /** Slower than "working": trying to connect is a wait, not Muse at work. */
        private const val MARK_CONNECT_SWEEP_MS = 2600L
        /** Frames per sweep: enough for every display frame of the slower sweep (2.6 s at 60 Hz). */
        private const val MARK_SWEEP_FRAMES = 156
        private const val MARK_GREY = 0xFF8E949C.toInt()
        private const val MARK_GREY_GLOW = 0xFFF2F4F7.toInt()
        /** The mark while the mic is off, the same warm red as the device's light. */
        private const val MARK_MUTED = 0xFFFF5A5F.toInt()
        /** The mark while muted with the device's light turned off: grey, like the offline mark. */
        private const val MARK_QUIET = 0xFF8E949C.toInt()
        /** The top button: a press shorter than this rests; longer is the hardware's mute. */
        private const val REST_PRESS_MS = 800L
        /** How long Wi-Fi must stay away before the home screen says so in words. */
        private const val OFFLINE_WORDS_MS = 120_000L
        /**
         * Where the Echo Show 5's top (mic) button sits above the screen, in design units (screen
         * px on its 960x480 panel). Other devices have no such button where this points.
         */
        private const val MIC_BUTTON_X = 305
        private const val MIC_HINT_W = 260
        private val MIC_HINT_BG = 0xE61C1F26.toInt()
        private const val PREF_CLOCK = "clock"
        private const val PREF_SECONDS = "clock_seconds"
        private const val PREF_LARGE = "clock_large"
        private const val REQ_PERMISSIONS = 2001
        private val AUTO_DIM_CHOICES = listOf(5, 10, 30, 60)
        /** In the order of the settings row. */
        private val SENSITIVITIES = listOf(WakeSensitivity.LOW, WakeSensitivity.DEFAULT, WakeSensitivity.HIGH)
        private const val PREF_AUTO_DIM_ENABLED = "auto_dim_enabled"
        private const val PREF_AUTO_DIM_MINUTES = "auto_dim_minutes"
        private const val AUTO_DIM_DEFAULT_MINUTES = 10
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(io.github.muserooms.service.PreviewLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        clock = readClock()
        geo = readScreenGeometry(this)
        ensureScreenUnlockedAndAwake()

        MuseRoomsRuntime.initialize(this)
        MuseRoomsService.start(this)

        blockLocalServiceWorkers()
        buildLayout()
        applyImmersiveFullscreen()
        window.decorView.post { applyImmersiveFullscreen() }
        requestRuntimePermissionsIfNeeded()

        // The mic level changes 25 times a second in a call; only the visualizer needs it,
        // so the rest of the screen renders only when something else changes.
        uiScope.launch {
            MuseRoomsRuntime.state.map { it.copy(micRms = 0) }.distinctUntilChanged().collect { st ->
                renderState(st)
            }
        }
        uiScope.launch {
            MuseRoomsRuntime.state.map { it.micRms }.distinctUntilChanged().collect { rms ->
                if (stageVisualizer.visibility == View.VISIBLE) {
                    stageVisualizer.updateState(MuseRoomsRuntime.state.value.callPhase, rms)
                }
                if (markState == "listening" && markPulse == null && museMark.visibility == View.VISIBLE) drawMarkLevel(rms)
            }
        }
        uiScope.launch {
            RoomControls.background.collect { bg ->
                room.setScene(bg.file, bg.kind == SceneKind.VIDEO)
                // A new scene drops its state loop: choose it again for the new one.
                lastScenePhase = ""
                renderState(MuseRoomsRuntime.state.value)
            }
        }
        uiScope.launch { WidgetControls.widgets.collect { updateWidget(); askWidgetHosts() } }
        uiScope.launch { PhoneNotices.shown.collect { wakeForNotices(it); renderNotices() } }
        uiScope.launch { PhoneNotices.icons.collect { renderNotices() } }
        uiScope.launch { MuseReadGate.question.collect { askMuseReads(it) } }
        uiScope.launch { CallOut.card.collect { askCallOut(it) } }
        uiScope.launch { WakeWords.state.collect { renderWakeWord(it); renderState(MuseRoomsRuntime.state.value) } }
        uiScope.launch { AppUpdater.notInstalled.collect { showCommandResult(getString(R.string.settings_update_not_installed)) } }
        uiScope.launch { VoiceRecorder.enrollment.session.collect { voiceCard.follow(it) } }
        uiScope.launch { WakeAsk.question.collect { askWakeWord(it) } }
        uiScope.launch { RecordAsk.question.collect { q -> dropPinPad(q); if (q != null) askRecordCalls() else recordCallsDialog?.dismiss() } }
        // A newer version found: the standby pill says so, and the settings row follows.
        uiScope.launch {
            kotlinx.coroutines.flow.combine(AppUpdater.available, AppUpdater.working, AppUpdater.autoHour, AppUpdater.autoOn) { _, _, _, _ -> }
                .collect { renderUpdate(); renderState(MuseRoomsRuntime.state.value) }
        }
        // A tap or "Hey Muse" while the device the owner set is away: the edge glows red once.
        uiScope.launch { MuseRoomsRuntime.talkRefused.collect { perimeterView.flash(MARK_MUTED) } }
        // A request that came during a call is asked about once the call is over.
        uiScope.launch {
            MuseRoomsRuntime.state.map { it.callPhase == CallPhase.IDLE }.distinctUntilChanged().collect { idle -> if (idle) askWidgetHosts() }
        }
        uiScope.launch { MuseBusy.at.collect { updateMuseMark(MuseRoomsRuntime.state.value, markShown) } }
        uiScope.launch {
            WidgetControls.shown.collect { shown ->
                // A widget asked for by name ("天気予報を表示して") comes forward over a look chosen earlier.
                if (shown != null && !callEngaged) {
                    stackPick = null
                    sideLook = null
                    centreLook = false
                    if (talkLook) setTalkLook(false)
                }
                // Asked for last: it takes the player's place.
                if (shown != null) musicAskedInCall = false
                updateWidget()
            }
        }
        uiScope.launch {
            BluetoothMusic.putAway.collect { at ->
                if (at == 0L) return@collect
                if (npFromCall) npFrontUntil = 0L
                if (callEngaged) { callWidget.removeCallbacks(musicCardAway); musicCardAway.run() }
                else if (widgetShown?.name == NOW_PLAYING_NAME) { stackPick = null; npQueueShown = false; centreLook = true; lastInteractionMs = at }
                updateWidget()
            }
        }
        uiScope.launch { BluetoothMusic.stopping.collect { renderState(MuseRoomsRuntime.state.value) } }
        uiScope.launch {
            var wasPlaying = false
            var lastTrack: String? = null
            BluetoothMusic.state.collect { s ->
                // Music starting puts its card at the front: drop a page the owner flipped to earlier.
                val playing = s.active && s.playback == "playing"
                val track = BluetoothMusicModel.trackKey(s)
                val newTrack = playing && wasPlaying && track != null && lastTrack != null && track != lastTrack
                musicHold.onMusic(playing)
                if ((playing && !wasPlaying || newTrack) && !musicHidden()) {
                    stackPick = null; npQueueShown = false
                    // Started from the phone too: the card comes forward over a centre look left by a voice pause,
                    // for a while; then the scene comes back to the centre.
                    if (!callEngaged && BluetoothMusic.voicePaused.value.not()) bringNowPlaying()
                }
                if (track != null) lastTrack = track
                // The iPhone stops its music for a moment to play a notification's sound: Muse's
                // music loop keeps on for a while, so the room does not jump back and forth.
                if (wasPlaying && !playing) {
                    musicStoppedAt = SystemClock.elapsedRealtime()
                    uiScope.launch { delay(MUSIC_LOOP_GRACE_MS + 50L); renderState(MuseRoomsRuntime.state.value) }
                }
                // Muse's music loop, when it has one, starts and stops with the music; the notice
                // line names the track.
                if (playing != wasPlaying || newTrack) renderState(MuseRoomsRuntime.state.value)
                wasPlaying = playing
                bindNowPlaying()
                updateWidget()
            }
        }
        uiScope.launch { BluetoothMusic.art.collect { bindNowPlaying() } }
        uiScope.launch {
            // "プレイリストを開いて": the card comes forward on its list page.
            BluetoothMusic.queueAsked.collect { at ->
                if (at == 0L) return@collect
                musicHold.release()
                if (callEngaged) showPlayerInCall()
                else {
                    bringNowPlaying()
                    lastInteractionMs = SystemClock.elapsedRealtime()
                }
                npQueueShown = true
                bindNowPlaying()
                updateWidget()
            }
        }
        uiScope.launch {
            // Muse paused the music: the card goes and the scene comes back to the centre.
            BluetoothMusic.voicePaused.collect { paused ->
                if (paused && widgetShown?.name == NOW_PLAYING_NAME) {
                    stackPick = null
                    sideLook = null
                    if (talkLook) setTalkLook(false)
                    // The centre, not the next widget in line, for a while (as after a drag there).
                    centreLook = true
                    lastInteractionMs = SystemClock.elapsedRealtime()
                }
                updateWidget()
            }
        }
        uiScope.launch {
            // Muse played or changed the music: its card comes to the front, in a call too.
            BluetoothMusic.asked.collect { at ->
                if (at == 0L) return@collect
                musicHold.release()
                stackPick = null
                npQueueShown = false
                // A look the owner chose earlier (centre, the talk card) gives way to the card,
                // and so does a left widget shown by name before: the music was asked for last.
                val askedMs = BluetoothMusic.askedMs
                // Asked for by name in a conversation, it stays for its time also when that ends first.
                if (!callEngaged || askedMs != null) {
                    bringNowPlaying(askedMs ?: BluetoothMusicModel.CARD_FRONT_MS)
                    npFromCall = callEngaged
                    val shown = WidgetControls.shown.value
                    if (shown != null && (askedMs != null || WidgetControls.widgets.value.firstOrNull { it.name == shown.name }?.right != true)) WidgetControls.hideShown()
                }
                // Another request while the card shows keeps it up a while longer.
                if (callEngaged) showPlayerInCall()
                updateWidget()
            }
        }
        uiScope.launch {
            io.github.muserooms.service.BrowserControls.allowed.collect { musePanel.showControl(it) }
        }
        uiScope.launch {
            io.github.muserooms.service.BrowserControls.control.collect {
                musePanel.setMuseWorking(it == io.github.muserooms.service.BrowserControls.Control.MUSE)
            }
        }
        uiScope.launch {
            SpaceControls.open.collect { req ->
                lastInteractionMs = SystemClock.elapsedRealtime()
                if (autoDimmed) restoreFromAutoDim()
                if (req != null) {
                    musePanel.open(req.url)
                } else {
                    // The page stays while the panel fades out, then goes.
                    musePanel.release(fadeMs = 420L)
                }
                renderState(MuseRoomsRuntime.state.value)
            }
        }
        uiScope.launch {
            RoomControls.cues.collect { cue ->
                lastInteractionMs = SystemClock.elapsedRealtime()
                if (autoDimmed) restoreFromAutoDim()
                when (cue) {
                    is RoomCue.Act -> room.playAction(cue.file)
                }
            }
        }
        restartClock()
        // Room effects, controls and playback still need their own one-second tick.
        uiScope.launch {
            while (isActive) {
                autoDimTick()
                driftChrome()
                updateChromeInk()
                updateWidget()
                if (widgetShown?.name == NOW_PLAYING_NAME || callWidgetShown?.name == NOW_PLAYING_NAME) bindNowPlaying()
                updateCallWidget(callEngaged && MuseRoomsRuntime.state.value.let { it.effectiveStage == ScreenStage.CALL && !it.videoCallEnabled })
                if (System.currentTimeMillis() / 1000 % 30 == 0L) RoomControls.refreshTime()
                refreshGlasses(force = true)
                // Wake on the next whole second, so the % checks hit.
                delay(1000L - System.currentTimeMillis() % 1000L)
            }
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        ensureScreenUnlockedAndAwake()
        applyImmersiveFullscreen()
    }

    private fun ensureScreenUnlockedAndAwake() {
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        getSystemService(KeyguardManager::class.java)?.requestDismissKeyguard(this, null)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        registerReceiver(volumeChanged, IntentFilter("android.media.VOLUME_CHANGED_ACTION"))
        renderState(MuseRoomsRuntime.state.value)
        applyImmersiveFullscreen()
        io.github.muserooms.kiosk.Kiosk.enter(this)
        MuseRoomsRuntime.refreshPermissions()
        val permissions = MuseRoomsRuntime.commandPermissions
        permissions.openSettings = ::openCommandSettings
        val command = permissions.takeOnReturn() ?: return
        uiScope.launch {
            val message = withContext(Dispatchers.IO) {
                command.retry(SystemClock.elapsedRealtime(), this@MainActivity) { name, params, owner ->
                    MuseRoomsRuntime.executeDeviceCommand(name, params, owner)
                }
            }
            showCommandResult(message)
        }
    }

    private fun openCommandSettings(command: CommandPermissions.Pending): Boolean {
        val intent = if (command.brightness) {
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName"))
        } else {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                ComponentName(this, MediaAccessService::class.java).flattenToString(),
            )
        }
        return try {
            startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    private fun showCommandResult(message: String) {
        commandBanner?.let { bannerLayer.removeView(it) }
        val banner = label(message, 23, true).apply {
            setTextColor(ink)
            background = roundedBg(mint, 25f)
            setPadding(24, 12, 24, 12)
            maxWidth = geo.designW - 96
            maxLines = 2
            ellipsize = android.text.TextUtils.TruncateAt.END
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        commandBanner = banner
        val layout = FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        layout.bottomMargin = 32
        bannerLayer.addView(banner, layout)
        banner.postDelayed({
            if (commandBanner === banner) {
                bannerLayer.removeView(banner)
                commandBanner = null
            }
        }, 5_000L)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        applyImmersiveFullscreen()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersiveFullscreen()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (pinOverlay != null) {
            closePinPad()
            return
        }
        if (::settingsOverlay.isInitialized && settingsOverlay.visibility == View.VISIBLE) {
            setSettingsShown(false)
            return
        }
        if (::musePanel.isInitialized && musePanel.visibility == View.VISIBLE) {
            if (!musePanel.back()) SpaceControls.close()
            return
        }
        val st = MuseRoomsRuntime.state.value
        when (st.effectiveStage) {
            ScreenStage.CALL -> {
                MuseRoomsRuntime.hangupCall("back_button")
                return
            }
            ScreenStage.SETUP -> {
                if (st.setupOverrideStep != null && st.hasSdkToken && st.isPaired) {
                    MuseRoomsRuntime.openSetupStep(null)
                    return
                }
            }
            ScreenStage.STANDBY -> {
                // Ignore Back on STANDBY so the resident display never leaves the screen.
                return
            }
        }
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }

    override fun onPause() {
        runCatching { unregisterReceiver(volumeChanged) }
        MuseRoomsRuntime.commandPermissions.openSettings = null
        resumed = false
        super.onPause()
        room.setActive(false)
    }

    private fun setSettingsShown(shown: Boolean) {
        settingsOverlay.visibility = if (shown) View.VISIBLE else View.GONE
        if (!shown) ownerUnlocked = false
        renderState(MuseRoomsRuntime.state.value)
    }

    override fun onDestroy() {
        if (::ringCard.isInitialized) { ringCard.removeCallbacks(callTick); ringCard.rest() }
        markPulse?.cancel()
        markPulse = null
        widgetWeb?.destroy()
        widgetWeb = null
        callWidgetWeb?.destroy()
        callWidgetWeb = null
        hostsDialog?.dismiss()
        io.github.muserooms.service.BrowserControls.bridge = null
        musePanel.release()
        room.release()
        MuseRoomsRuntime.attachVideoSurface(null)
        callLiveSurface?.release()
        callLiveSurface = null
        clockJob?.cancel()
        chatDialog?.dismiss()
        uiScope.cancel()
        super.onDestroy()
    }

    /** Once the window has settled at a size the layout was not made for: makes it anew, for that size. */
    private val fitScreen = Runnable {
        val bars = rootFrame.rootWindowInsets?.isVisible(WindowInsets.Type.systemBars()) ?: true
        if (!isDestroyed && !bars && fitScreenGeometry(this, rootFrame.width, rootFrame.height)) recreate()
    }

    private fun applyImmersiveFullscreen() {
        window.insetsController?.let { ctrl ->
            ctrl.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
            ctrl.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun requestRuntimePermissionsIfNeeded() {
        val required = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_ADVERTISE)
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }
        val needed = required.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }

        if (needed.isNotEmpty()) {
            requestPermissions(needed.toTypedArray(), REQ_PERMISSIONS)
        } else {
            MuseRoomsRuntime.refreshPermissions()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        MuseRoomsRuntime.refreshPermissions()
    }

    private fun buildLayout() {
        rootFrame = FrameLayout(this).apply {
            addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                v.removeCallbacks(fitScreen)
                if (geo.misses(v.width, v.height)) v.postDelayed(fitScreen, FIT_SCREEN_MS)
            }
            setBackgroundColor(0xFF11172E.toInt())
        }
        // Tapping anywhere on the scene (outside the buttons) starts a call.
        room = RoomView(this, geo).apply {
            setOnClickListener {
                val st = MuseRoomsRuntime.state.value
                if (st.effectiveStage == ScreenStage.STANDBY && st.errorSeverity == ErrorSeverity.NONE &&
                    !st.hardwareMicMuted) {
                    MuseRoomsRuntime.startVoiceCall()
                }
                if (st.effectiveStage == ScreenStage.STANDBY && st.hardwareMicMuted) flashMicHint()
            }
        }
        room.onTap = { x -> onRoomTap(x) }
        // On the home screen a drag rests in one of three places: centre, or beside a side's widgets.
        room.snapStops = {
            val st = MuseRoomsRuntime.state.value
            // Elsewhere (a call, muse.ai) the scene springs back to where it rests.
            if (st.effectiveStage != ScreenStage.STANDBY || musePanel.isOpen || callHoldsRoom()) listOf(room.restShift)
            else buildList {
                // The left stop is always there: with no widget yet, a widget says how to get one.
                add(widgetShiftPx)
                add(0f)
                add(-callShiftPx) // the talk card, where a call's captions go
            }
        }
        room.onSnap = snap@{ to ->
            if (MuseRoomsRuntime.state.value.effectiveStage != ScreenStage.STANDBY || musePanel.isOpen || callHoldsRoom()) return@snap
            lastInteractionMs = SystemClock.elapsedRealtime()
            sideLook = if (to > 0f) false else null
            centreLook = to == 0f
            setTalkLook(to < 0f)
            stackPick = null
            snapped = true
            updateWidget()
        }
        room.onDrag = { on -> if (!on || MuseRoomsRuntime.state.value.effectiveStage == ScreenStage.STANDBY) hideHomeForDrag(on) }
        rootFrame.addView(room, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        standbyContainer = buildStandbyLayout()
        callContainer = buildCallLayout()
        setupContainer = buildSetupLayout()
        suspendedPanel = buildSuspendedLayout()
        settingsOverlay = buildSettingsOverlay()

        perimeterView = PerimeterFrameView(this).apply {
            voiceLevel = { m ->
                if (m == PerimeterFrameView.SignalMode.SPEAKING) io.github.muserooms.service.VoiceLevel.current()
                else (MuseRoomsRuntime.state.value.micRms / 1800f).coerceIn(0f, 1f)
            }
        }
        dimScrimView = View(this).apply {
            setBackgroundColor(0x33000000)
            visibility = View.GONE
            isClickable = false
        }

        restShade = View(this).apply { visibility = View.GONE }
        rootFrame.addView(restShade, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        rootFrame.addView(callScrim, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        // One window for the talk card and the call's card, under both layers' contents: it follows
        // whichever is up, so a call started from the talk card keeps the same window.
        val cardLayer = FrameLayout(this)
        cardGlass = FrameLayout(this).frosted(CARD_RADIUS, 0x8C10162A.toInt()).apply {
            visibility = View.GONE
        }
        cardLayer.place(cardGlass, glassX, glassY, glassW, glassH)
        rootFrame.addView(cardLayer, canvasParams(cardLayer))
        rootFrame.addView(standbyContainer, canvasParams(standbyContainer))
        rootFrame.addView(callContainer, canvasParams(callContainer))
        rootFrame.viewTreeObserver.addOnPreDrawListener { followCard(); true }
        // Over the call layer, not in it: the way out shows from the moment a call starts,
        // before the conversation card. At the screen's lower right, the card's corner.
        rootFrame.placeScaled(hangupBtn, glassX + glassW - 76, glassY + glassH - 76, 60, 60)
        rootFrame.addView(setupContainer, canvasParams(setupContainer))
        rootFrame.addView(suspendedPanel, canvasParams(suspendedPanel))
        musePanel = MuseWebPanel(this, geo) { SpaceControls.close() }.apply { visibility = View.GONE }
        // Muse reads and uses the page shown; each step counts as use, so the browser stays open.
        io.github.muserooms.service.BrowserControls.bridge = object : io.github.muserooms.service.BrowserControls.Bridge {
            override suspend fun eval(script: String): String? = withContext(Dispatchers.Main) {
                lastInteractionMs = SystemClock.elapsedRealtime()
                musePanel.eval(script)
            }
            override suspend fun back(): Boolean = withContext(Dispatchers.Main) {
                lastInteractionMs = SystemClock.elapsedRealtime()
                musePanel.isOpen && musePanel.back(fromMuse = true)
            }
            override suspend fun settle(maxMs: Long) = withContext(Dispatchers.Main) { musePanel.settle(maxMs) }
        }
        rootFrame.addView(musePanel, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        // Muse's mark, top left on every screen; its colour tells online, offline or suspended.
        museMark = ImageView(this).apply {
            setImageBitmap(markBitmap(MUSE_BLUE, false))
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        geo.mark.let { rootFrame.placeScaled(museMark, it.x, it.y, it.w, it.h) }
        micHint = buildMicHint()
        // Centred under the button: the pill is up to MIC_HINT_W wide.
        rootFrame.placeScaled(micHint, MIC_BUTTON_X - MIC_HINT_W / 2, 2, MIC_HINT_W, 46)
        volumeHud = buildVolumeHud()
        rootFrame.placeScaled(volumeHud, (geo.designW - VOLUME_HUD_W) / 2, 20, VOLUME_HUD_W, 48)
        museMark.contentDescription = getString(R.string.cd_settings)
        museMark.setOnClickListener {
            if (MuseRoomsRuntime.state.value.effectiveStage == ScreenStage.CALL) return@setOnClickListener
            lastInteractionMs = SystemClock.elapsedRealtime()
            withOwner {
                ownerUnlocked = true
                renderSettings(MuseRoomsRuntime.state.value)
                setSettingsShown(true)
            }
        }
        // iPhone notices sit over the clock and over the mark, under the settings.
        noticeLayer = FrameLayout(this).apply { translationX = standbyContainer.translationX }
        // A window over the clock that clips: a card rises into it at its lower edge and leaves at the top.
        noticeStack = FrameLayout(this)
        noticeLayer.place(noticeStack, geo.leftPaneX, 0, geo.paneW, NOTICE_TOP + 2 * NOTICE_H + NOTICE_GAP + 2)
        rootFrame.addView(noticeLayer, canvasParams(noticeLayer))
        rootFrame.addView(settingsOverlay, canvasParams(settingsOverlay))
        rootFrame.addView(perimeterView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        rootFrame.addView(dimScrimView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        bannerLayer = FrameLayout(this)
        rootFrame.addView(bannerLayer, canvasParams(bannerLayer))

        setContentView(rootFrame)
        updateClockText()
    }

    private val mint = 0xFFF5F5F5.toInt() // Muse accent (dark appearance)
    private val ink = 0xFF141414.toInt()

    private fun label(value: CharSequence, size: Int, bold: Boolean = false) = TextView(this).apply {
        text = value
        setTextSize(TypedValue.COMPLEX_UNIT_PX, size.toFloat())
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        includeFontPadding = false
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun TextView.icon(id: Int, size: Int, color: Int = Color.WHITE) {
        val image = getDrawable(id)!!.mutate()
        image.setTint(color)
        image.setBounds(0, 0, size, size)
        compoundDrawablePadding = 10
        setCompoundDrawables(image, null, null, null)
    }

    // In design units: inside a layer laid out at the design size and scaled to the screen
    // (see [canvasParams]). On the Echo Show 5's 960x480 panel these are screen px.
    private fun FrameLayout.place(view: View, x: Int, y: Int, w: Int, h: Int) {
        addView(view, FrameLayout.LayoutParams(w, h).apply { leftMargin = x; topMargin = y })
    }

    /**
     * For a full-screen layer: lays [layer] out at the design size and scales it to fill the
     * screen from its top left corner. At a scale of 1 it simply fills the screen.
     */
    private fun canvasParams(layer: View): FrameLayout.LayoutParams {
        if (geo.scale == 1f) return FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT)
        layer.scaleTo(geo.scale)
        return FrameLayout.LayoutParams(geo.designW, geo.designH)
    }

    /** Places [view] on the screen-sized root at a design-unit box, drawn at the screen's scale. */
    private fun FrameLayout.placeScaled(view: View, x: Int, y: Int, w: Int, h: Int) {
        view.scaleTo(geo.scale)
        addView(view, FrameLayout.LayoutParams(w, h).apply { leftMargin = geo.px(x); topMargin = geo.px(y) })
    }

    private fun View.scaleTo(scale: Float) {
        if (scale == 1f) return
        pivotX = 0f
        pivotY = 0f
        scaleX = scale
        scaleY = scale
    }

    private fun roundButton(id: Int, description: String, action: () -> Unit) = label("", 1).apply {
        background = roundedBg(0x12FFFFFF, 27f, 0x2BFFFFFF, 1)
        icon(id, 26)
        setPadding(14, 0, 14, 0)
        contentDescription = description
        setOnClickListener { action() }
    }

    // Our own volume display: the hardware keys change the media volume without Android's panel.
    private lateinit var volumeHud: FrameLayout
    private lateinit var volumeFill: View
    private val hideVolumeHud = Runnable { volumeHud.animate().alpha(0f).setDuration(360L).start() }
    private val volumeChanged = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.getIntExtra("android.media.EXTRA_VOLUME_STREAM_TYPE", -1) != AudioManager.STREAM_MUSIC) return
            // The call turning the music down or back up is not shown; a change from the phone is,
            // and Muse's voice follows it.
            if (io.github.muserooms.service.CallVolume.selfChange()) return
            if (!io.github.muserooms.service.CallVolume.ducked) io.github.muserooms.service.CallVolume.syncVoice(context)
            showVolumeHud()
        }
    }

    /**
     * Points at the device's top (mic) button, like a hardware-button hint on a tablet: shown
     * only when talking is wanted and the mic is off. A small pill under the top edge with a
     * notch pointing up at the button.
     */
    private lateinit var micHint: LinearLayout
    private var micHintUntil = 0L
    private val micHintTick = Runnable { updateMicHint(MuseRoomsRuntime.state.value) }

    private fun buildMicHint() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        alpha = 0f
        visibility = View.GONE
        addView(ImageView(context).apply {
            setImageBitmap(Bitmap.createBitmap(18, 9, Bitmap.Config.ARGB_8888).also { b ->
                val path = Path().apply { moveTo(0f, 9f); lineTo(9f, 0f); lineTo(18f, 9f); close() }
                Canvas(b).drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MIC_HINT_BG })
            })
        }, LinearLayout.LayoutParams(18, 9))
        addView(label(getString(R.string.mic_hint_press), 17, true).apply {
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = roundedBg(MIC_HINT_BG, 17f, 0, 0)
            setPadding(18, 0, 18, 0)
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, 34))
    }

    private fun flashMicHint() {
        micHintUntil = SystemClock.uptimeMillis() + 3_000L
        updateMicHint(MuseRoomsRuntime.state.value)
    }

    private fun updateMicHint(st: MuseRoomsUiState) {
        if (!::micHint.isInitialized) return
        val now = SystemClock.uptimeMillis()
        val inCall = st.effectiveStage == ScreenStage.CALL && st.callPhase != CallPhase.IDLE
        val show = st.hardwareMicMuted && (inCall || now < micHintUntil)
        micHint.removeCallbacks(micHintTick)
        if (show && !inCall) micHint.postDelayed(micHintTick, micHintUntil - now + 20L)
        if (!st.hardwareMicMuted) micHintUntil = 0L
        micHint.fadeTo(show, ms = 300L)
    }

    private fun buildVolumeHud() = FrameLayout(this).apply {
        alpha = 0f
        background = roundedBg(0xD11C1F26.toInt(), 24f, 0x1FFFFFFF, 1)
        elevation = 12f
        addView(ImageView(context).apply {
            setImageResource(R.drawable.ic_volume)
            alpha = 0.92f
        }, FrameLayout.LayoutParams(26, 26).apply { leftMargin = 18; topMargin = 11 })
        val trackW = VOLUME_HUD_W - 62 - 22
        addView(View(context).apply { background = roundedBg(0x38FFFFFF, 3f, 0, 0) },
            FrameLayout.LayoutParams(trackW, 6).apply { leftMargin = 62; topMargin = 21 })
        volumeFill = View(context).apply { background = roundedBg(0xFFFFFFFF.toInt(), 3f, 0, 0) }
        addView(volumeFill, FrameLayout.LayoutParams(0, 6).apply { leftMargin = 62; topMargin = 21 })
    }

    private fun showVolumeHud() {
        val audio = getSystemService(AudioManager::class.java) ?: return
        val level = MuseRoomsRuntime.echoPhone?.takeIf { it.talking }?.loudness?.level
            ?: (io.github.muserooms.service.CallVolume.musicIndex(audio).toFloat() /
                io.github.muserooms.service.CallVolume.top(audio))
        val trackW = VOLUME_HUD_W - 62 - 22
        val target = (trackW * level).toInt()
        val lp = volumeFill.layoutParams as FrameLayout.LayoutParams
        if (volumeHud.alpha < 0.05f) {
            lp.width = target
            volumeFill.layoutParams = lp
        } else {
            android.animation.ValueAnimator.ofInt(lp.width, target).apply {
                duration = 160L
                addUpdateListener { lp.width = it.animatedValue as Int; volumeFill.layoutParams = lp }
                start()
            }
        }
        volumeHud.removeCallbacks(hideVolumeHud)
        volumeHud.animate().alpha(1f).setDuration(200L).start()
        volumeHud.postDelayed(hideVolumeHud, VOLUME_HUD_MS)
    }

    private var restKeyDown = 0L
    private var restKeyMuted = false

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // The top (mic) button, remapped from POWER to F12 by the device's gating.kl. Holding it
        // mutes the mic in hardware; a short press while the mic is on rests or wakes the screen.
        if (event.keyCode == KeyEvent.KEYCODE_F12) {
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                restKeyDown = event.eventTime
                restKeyMuted = MuseRoomsRuntime.state.value.hardwareMicMuted
            } else if (event.action == KeyEvent.ACTION_UP && restKeyDown != 0L) {
                val short = event.eventTime - restKeyDown < REST_PRESS_MS
                android.util.Log.i("MuseRoomsRest", "top button held ${event.eventTime - restKeyDown} ms (muted at press: $restKeyMuted)")
                restKeyDown = 0L
                // A short press rests or wakes the screen, mic on or not. While muted the device also
                // turns its red light off and keeps the mic cut: muted and asleep.
                if (short) toggleRest()
            }
            return true
        }
        val up = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP
        if (!up && event.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN) {
            // On the phone the keys are the caller's volume.
            val phone = MuseRoomsRuntime.echoPhone?.takeIf { it.talking }
            phone?.loudness?.step(up)
            // While a call has the music down, the key moves the level it comes back to.
            if (phone == null && !io.github.muserooms.service.CallVolume.step(this, up)) {
                getSystemService(AudioManager::class.java)?.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                    if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0)
                io.github.muserooms.service.CallVolume.syncVoice(this)
            }
            showVolumeHud()
        }
        return true
    }

    private fun toggleRest() {
        val st = MuseRoomsRuntime.state.value
        autoDimmed = false
        lastInteractionMs = SystemClock.elapsedRealtime()
        if (st.resting) MuseRoomsRuntime.setResting(false)
        else if (st.effectiveStage == ScreenStage.STANDBY && st.callPhase == CallPhase.IDLE) MuseRoomsRuntime.setResting(true)
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN && MuseRoomsRuntime.state.value.resting) {
            // A touch while resting only wakes the screen.
            autoDimmed = false
            MuseRoomsRuntime.setResting(false)
            lastInteractionMs = SystemClock.elapsedRealtime()
            swallowTouch = true
            return true
        }
        if (event.actionMasked == MotionEvent.ACTION_DOWN) {
            lastInteractionMs = SystemClock.elapsedRealtime()
            if (autoDimmed) {
                // The touch that wakes the screen from auto night mode does nothing else.
                restoreFromAutoDim()
                swallowTouch = true
                return true
            }
        }
        if (swallowTouch) {
            if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
                swallowTouch = false
            }
            return true
        }
        return super.dispatchTouchEvent(event)
    }

    private fun buildSuspendedLayout() = FrameLayout(this).apply {
        visibility = View.GONE
        // The lake and its veil, used when Muse has not saved a "sleeping" clip of its own.
        suspendedBackdrop = FrameLayout(context).apply {
            addView(ImageView(context).apply {
                setImageResource(R.drawable.lake)
                scaleType = ImageView.ScaleType.CENTER_CROP
            }, MATCH_PARENT, MATCH_PARENT)
            addView(View(context).apply { setBackgroundColor(0xC209152D.toInt()) }, MATCH_PARENT, MATCH_PARENT)
        }
        addView(suspendedBackdrop, MATCH_PARENT, MATCH_PARENT)
        // A calm status page: one clear line and a short hint; the mark at top left shows the state.
        suspendedTitle = label(getString(R.string.suspended_title), 34, true).apply { letterSpacing = 0.01f }
        suspendedHint = label(getString(R.string.suspended_hint), 20).apply { alpha = 0.65f }
        // A little below the middle, as at 960x480.
        val mid = (geo.designH - ScreenGeometry.DESIGN_H) / 2
        place(suspendedTitle, 0, mid + 186, geo.designW, 50)
        place(suspendedHint, 0, mid + 244, geo.designW, 32)
        // Over Muse's sleeping clip the words stay away until a tap, then leave on their own.
        suspendedTip = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(0xC22A2C31.toInt())
            setPadding(0, 32, 0, 0)
            alpha = 0f
            // A soft white title over a light grey hint, a little below the middle.
            addView(label(getString(R.string.suspended_title), 30).apply {
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                setTextColor(0xFFF4F5F7.toInt())
                letterSpacing = 0.02f
            }, LinearLayout.LayoutParams(MATCH_PARENT, 44))
            addView(label(getString(R.string.suspended_hint), 18).apply {
                setTextColor(0xFFD9DCE2.toInt())
                letterSpacing = 0.02f
            }, LinearLayout.LayoutParams(MATCH_PARENT, 28).apply { topMargin = 14 })
        }
        addView(suspendedTip, MATCH_PARENT, MATCH_PARENT)
        setOnClickListener {
            if (!sleepLook) return@setOnClickListener
            removeCallbacks(hideSuspendedTip)
            suspendedTip.animate().alpha(1f).setDuration(450L).start()
            postDelayed(hideSuspendedTip, SUSPENDED_TIP_MS)
        }
    }

    /** With Muse's own sleeping clip the room alone says it: no lake, no words, just the faint mark. */
    private fun setSleepLook(on: Boolean) {
        if (on == sleepLook) return
        sleepLook = on
        val v = if (on) View.GONE else View.VISIBLE
        listOf(suspendedBackdrop, suspendedTitle, suspendedHint).forEach { it.visibility = v }
        suspendedPanel.removeCallbacks(hideSuspendedTip)
        suspendedTip.alpha = 0f
    }

    // The room (RoomView) sits behind this; standby only adds the clock and a few quiet controls.
    private fun buildStandbyLayout() = FrameLayout(this).apply {
        fun TextView.soften() = setShadowLayer(8f, 0f, 1f, CLOCK_SHADOW)
        clockTextView = label("", clock.size).apply {
            maxLines = 1
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
            letterSpacing = -0.03f
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            soften()
        }
        place(clockTextView, 40, 22, 520, 140)
        dateTextView = label("", DATE_SIZE).apply {
            maxLines = 1
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            soften()
        }
        place(dateTextView, 48, 158, 500, 40)
        talk = label("", 19, true).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            // Room for a long notice on its one line: the screen less the margins of the mark and clock.
            maxWidth = NOTICE_MAX_W
            visibility = View.GONE
        }
        // At the bottom centre, away from the clock; only as wide as its words.
        addView(talk, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, 52,
            Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM).apply { bottomMargin = 28 })
        // A widget Muse made sits under the small clock; Muse moves over on the scene to make room.
        widgetCard = FrameLayout(context).frosted(CARD_RADIUS, WIDGET_GLASS_TINT).apply { visibility = View.GONE }
        widgetImage = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        widgetCard.addView(widgetImage, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        geo.widgetBox(full = false).let { place(widgetCard, it.x, it.y, it.w, it.h) }
        // No shadow and no rim: the glass alone sets the card off the scene.
        // Like a stack on iOS: a swipe up or down on the card flips to the next widget on that side.
        val flips = android.view.GestureDetector(context, object : android.view.GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            // A plain tap still goes to the room, as before the stack.
            override fun onSingleTapUp(e: MotionEvent): Boolean { onRoomTap((widgetCard.x + e.x) * geo.scale); return true }
            override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
                if (kotlin.math.abs(vy) < 500f || kotlin.math.abs(vy) < kotlin.math.abs(vx)) return false
                flipStack(if (vy < 0) 1 else -1)
                return true
            }
        })
        // Over the page: widget pages have no buttons, so the card takes the touches for the stack.
        widgetCard.addView(View(context).apply {
            elevation = 1f
            setOnTouchListener { _, ev -> flips.onTouchEvent(ev) }
        }, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        // Above that, the now-playing card: its buttons take their taps, and the rest falls through to the stack.
        widgetCard.addView(buildNowPlayingCard(geo.widgetBox(full = false)), FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        stackDots = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            visibility = View.GONE
        }
        // The talk card: where a call's captions sit, with the last conversation and a tap to talk.
        // Its window is [cardGlass], shared with the call: a call started here keeps the same window.
        talkCard = FrameLayout(context).apply {
            visibility = View.GONE
            setOnClickListener {
                val st = MuseRoomsRuntime.state.value
                if (st.effectiveStage == ScreenStage.STANDBY && st.errorSeverity == ErrorSeverity.NONE && !st.hardwareMicMuted) {
                    val wasEngaged = callEngaged
                    val wasFromTalk = callFromTalkMs
                    callEngaged = true // straight to the captions, as after a tap in a call
                    // The card is already where the call's card goes: it becomes that card in place.
                    callFromTalkMs = SystemClock.elapsedRealtime()
                    // Refused (just hung up, or the phone is away): nothing changes, so neither does the card.
                    if (!MuseRoomsRuntime.startVoiceCall()) {
                        callEngaged = wasEngaged
                        callFromTalkMs = wasFromTalk
                    }
                }
                if (st.effectiveStage == ScreenStage.STANDBY && st.hardwareMicMuted) flashMicHint()
            }
        }
        talkText = LastTalkView(context, label("", 22).apply {
            setLineSpacing(0f, 1.25f)
            setTextColor(Color.WHITE)
            setPadding(0, 24, 0, 0)
        }, CAPTION_FADE_PX) { talkCard.performClick() }
        // From the card's top edge, so old lines fade out inside it.
        talkCard.addView(talkText, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT).apply { setMargins(24, 0, 24, 76) })
        talkHint = label("", 19, true).apply {
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setTextColor(0xD9FFFFFF.toInt())
        }
        talkCard.addView(talkHint, FrameLayout.LayoutParams(MATCH_PARENT, 52, Gravity.BOTTOM).apply { setMargins(24, 0, 24, 14) })
        place(talkCard, glassX, glassY, glassW, glassH)
        // A call, in the same window; over the talk card.
        ringCard = buildCallCard()
        place(ringCard, glassX, glassY, glassW, glassH)
        geo.widgetBox(full = false).let { place(stackDots, it.right + 4, it.y, 12, it.h) }
        micState = label("", 17, true).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL }
        place(micState, geo.designW - 360, 82, 320, 40)
        // Night mode turns on by itself after a while untouched, and settings open from the Muse
        // mark at top left, so the home screen has no buttons.
    }

    /**
     * Shows the widget due now (one Muse asked for, else one in its daily window) on the
     * home screen only, and moves Muse over to the right on the scene to make room.
     */
    private fun updateWidget() {
        if (!::widgetCard.isInitialized) return
        val st = MuseRoomsRuntime.state.value
        val waitingCall = st.effectiveStage == ScreenStage.CALL && !callEngaged
        val home = (st.effectiveStage == ScreenStage.STANDBY || waitingCall) && st.suspendedVmId == null && st.isPaired &&
            !musePanel.isOpen && (talk.visibility != View.VISIBLE || !realNoticeShown)
        val nowMs = System.currentTimeMillis()
        val now = java.time.LocalTime.now()
        if (sideLook != null && (!home || SystemClock.elapsedRealtime() - lastInteractionMs > SIDE_LOOK_MS)) sideLook = null
        if (centreLook && (!home || SystemClock.elapsedRealtime() - lastInteractionMs > SIDE_LOOK_MS)) centreLook = false
        if (talkLook && (!home || SystemClock.elapsedRealtime() - lastInteractionMs > SIDE_LOOK_MS)) setTalkLook(false)
        val base = when {
            !home -> null
            centreLook || talkLook || ringShown -> null
            sideLook == true -> WidgetControls.forSide(true, nowMs, now)
            sideLook == false -> leftWidget(nowMs, now)
            // What was asked for last comes first: a widget shown by name, then the music.
            else -> askedWidget(nowMs, now) ?: nowPlayingWidget() ?: WidgetControls.current(nowMs, now) ?: memoWidget()
        }
        if (stackPick != null && SystemClock.elapsedRealtime() - lastInteractionMs > SIDE_LOOK_MS) stackPick = null
        val due = base?.let { b -> stackPick?.let { p -> stackFor(b.right).firstOrNull { it.name == p } } ?: b }
        val same = due?.name == widgetShown?.name && due?.stamp == widgetShown?.stamp
        if (!same) {
            // Debug builds only: why the card changed, to follow a flicker.
            if (io.github.muserooms.BuildConfig.DEBUG) android.util.Log.d("MuseRoomsWidget",
                "show ${due?.name} (was ${widgetShown?.name}) home=$home stage=${st.effectiveStage} engaged=$callEngaged " +
                    "centre=$centreLook side=$sideLook talk=$talkLook front=${npFrontUntil - SystemClock.elapsedRealtime()} " +
                    "play=${BluetoothMusic.state.value.playback} active=${BluetoothMusic.state.value.active} pill=${talk.visibility == View.VISIBLE}/music=$musicNoticeShown/real=$realNoticeShown")
            widgetShown = due
            if (due != null) loadWidget(due)
            renderState(st)
        }
        if (due != null) moveChrome(due.right, due.full) else if (!widgetCardShown) moveChrome(false, false)
        showWidgetCard(due != null && !homeDragging && !dragSettling())
        updateStackDots(due)
        applyClockVisibility()
    }

    /** One side's stack; on the left the now-playing card and the memo card (display.card's note) come first. */
    private fun stackFor(right: Boolean): List<Widget> =
        if (right) WidgetControls.stack(true)
        // Before Muse has made any widget, the how-to card comes last in the stack (after the music card).
        else listOfNotNull(nowPlayingWidget(front = false), memoWidget()) + WidgetControls.stack(false) + listOfNotNull(howToWidget())

    /** The widget Muse asked for with widget.show, while it is due. */
    private fun askedWidget(nowMs: Long, now: java.time.LocalTime): Widget? =
        WidgetControls.current(nowMs, now)?.takeIf { w -> WidgetControls.shown.value?.name == w.name }

    /** The left side's widget: the phone's music, one Muse asked for there, the side's widget, or the memo. */
    private fun leftWidget(nowMs: Long, now: java.time.LocalTime): Widget? =
        nowPlayingWidget(front = false) ?: askedWidget(nowMs, now)?.takeIf { !it.right }
            ?: WidgetControls.forSide(false, nowMs, now) ?: memoWidget() ?: howToWidget()

    private var howToCache: Widget? = null

    /** With no widget at all yet, the left side shows one that says how to get them. */
    private fun howToWidget(): Widget? {
        if (WidgetControls.stack(false).isNotEmpty() || WidgetControls.stack(true).isNotEmpty()) return null
        howToCache?.let { return it }
        fun esc(t: String) = t.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        val f = java.io.File(cacheDir, "howto-widget.html")
        f.writeText(HOWTO_PAGE
            .replace("{{TITLE}}", esc(getString(R.string.widget_howto_title)))
            .replace("{{LEAD}}", esc(getString(R.string.widget_howto_lead)))
            .replace("{{EX1}}", esc(getString(R.string.widget_howto_example1)))
            .replace("{{EX2}}", esc(getString(R.string.widget_howto_example2))))
        return Widget(HOWTO_NAME, f, html = true, from = null, to = null, stamp = 1L).also { howToCache = it }
    }

    private var nowPlayingEntry: Widget? = null
    /** The notice line names the track: it gives way to a widget, unlike a real notice. */
    private var musicNoticeShown = false
    private var realNoticeShown = false
    private var npTitleAt = 0L
    /** Until when the music card stays at the front by itself (elapsedRealtime). */
    private var npFrontUntil = 0L
    /** The card's time was given in a conversation: it does not wait for the end of it. */
    private var npFromCall = false

    /**
     * The iPhone sends its ringtone as Bluetooth music: from a ring until music starts again after
     * the call, the phone's playback is not shown as music (no card, no line, no music loop).
     */
    private val musicHold = MusicHold(SystemClock::elapsedRealtime)
    private fun musicHidden() = musicHold.held || ringShown || MuseRoomsRuntime.state.value.phoneCalls.busy
    private val npAway = Runnable { nowPlayingAway() }

    /**
     * The track playing from the phone, for the notice line while the scene is in the centre
     * (no card shown): "title · artist". Empty otherwise.
     */
    private fun nowPlayingNotice(): String {
        if (widgetShown != null || musicHidden()) return ""
        val now = SystemClock.elapsedRealtime()
        // The card is due: no track on the line meanwhile, even in a gap between its updates.
        if (now < npFrontUntil && !centreLook) return ""
        val s = BluetoothMusic.state.value
        if (!BluetoothMusicModel.playingNow(s, now)) return ""
        val title = s.title?.trim().orEmpty().ifEmpty { return "" }
        return listOfNotNull(title, s.artist?.trim()?.takeIf { it.isNotEmpty() }).joinToString("  ·  ")
    }

    /** The music card to the front for [ms], over a look chosen earlier. */
    private fun bringNowPlaying(ms: Long = BluetoothMusicModel.CARD_FRONT_MS) {
        npFrontUntil = SystemClock.elapsedRealtime() + ms
        npFromCall = false
        centreLook = false; sideLook = null; stackPick = null
        if (talkLook) setTalkLook(false)
        rootFrame.removeCallbacks(npAway)
        rootFrame.postDelayed(npAway, ms + 50)
    }

    /** Its time is up: back to the centre, unless the owner is still using the card. */
    private fun nowPlayingAway() {
        val now = SystemClock.elapsedRealtime()
        // Not while a call is on: "Hey Muse, 次の曲" near the end would send the card away and bring it back.
        if (MuseRoomsRuntime.state.value.callPhase != CallPhase.IDLE) {
            if (npFromCall && callEngaged) return
            npFrontUntil = now + NP_CALL_WAIT_MS + 50
            rootFrame.removeCallbacks(npAway)
            rootFrame.postDelayed(npAway, NP_CALL_WAIT_MS)
            return
        }
        // The line may name the track again now.
        if (widgetShown?.name != NOW_PLAYING_NAME || stackPick != null) { updateWidget(); renderState(MuseRoomsRuntime.state.value); return }
        val idle = now - lastInteractionMs
        if (idle < BluetoothMusicModel.CARD_FRONT_MS) {
            npFrontUntil = lastInteractionMs + BluetoothMusicModel.CARD_FRONT_MS
            rootFrame.postDelayed(npAway, BluetoothMusicModel.CARD_FRONT_MS - idle + 50)
            updateWidget()
            return
        }
        npQueueShown = false
        centreLook = true
        lastInteractionMs = now
        updateWidget()
    }

    /**
     * The phone's Bluetooth music as an entry of the left stack. [front]: whether it comes to the
     * front by itself, while it plays and for a while after (not after Muse paused it). Otherwise
     * it stays in the left stack while the phone is connected, to play from the screen.
     */
    private fun nowPlayingWidget(front: Boolean = true): Widget? {
        if (front && musicHidden()) return null
        val s = BluetoothMusic.state.value
        val shown = if (front) BluetoothMusicModel.cardFront(s, SystemClock.elapsedRealtime(), npFrontUntil) &&
            !(BluetoothMusic.voicePaused.value && s.playback != "playing")
        else s.active
        if (!shown) return null
        // The card is drawn natively and kept up to date by bindNowPlaying, so its stamp never changes.
        return nowPlayingEntry ?: Widget(NOW_PLAYING_NAME, File(cacheDir, "now-playing"), html = false,
            from = null, to = null, stamp = 0L).also { nowPlayingEntry = it }
    }

    private lateinit var nowPlayingCard: FrameLayout
    private lateinit var npArt: ImageView
    private lateinit var npArtNote: TextView
    private lateinit var npTitle: TextView
    private lateinit var npArtist: TextView
    private lateinit var npDetail: TextView
    private lateinit var npElapsed: TextView
    private val npScrollers = HashMap<TextView, TextScroller>()
    private lateinit var npLength: TextView
    private lateinit var npTrack: View
    private lateinit var npProgress: View
    private lateinit var npPlay: ImageView
    private lateinit var npQueueButton: ImageView
    private lateinit var npQueueList: LinearLayout
    private lateinit var npQueueEmpty: TextView
    /** The track's art, title, artist and time; hidden while the playlist shows in their place. */
    private var npInfoViews: List<View> = emptyList()
    /** How many playlist rows fit on the card. */
    private var npQueueRows = 0
    /** Where the row of buttons begins, with a little room above it. */
    private var npButtonsTop = 0
    /** The playlist shows in place of the track's details; back to the track after a minute untouched. */
    private var npQueueShown = false
    /** What the playlist rows show now, so they are rebuilt only when it changes. */
    private var npQueueKey = ""
    /** The track the rows were built around, so a step to the next or previous one can glide. */
    private var npQueueCurrent: Int? = null
    private var npQueueGlide: android.animation.ValueAnimator? = null

    /**
     * The now-playing card, laid out in [box] (design units): cover art (or a plain note) with the
     * title, artist and time beside it, a thin progress line, and previous, play/pause and next.
     */
    private fun buildNowPlayingCard(box: io.github.muserooms.screen.Box): FrameLayout = FrameLayout(this).apply {
        visibility = View.GONE
        elevation = 2f
        // Over the card's frosted glass and tint, about as dark as the memo page on the same glass.
        setBackgroundColor(0x33141C30)
        nowPlayingCard = this
        fun at(v: View, x: Int, y: Int, w: Int, h: Int) =
            addView(v, FrameLayout.LayoutParams(w, h).apply { leftMargin = x; topMargin = y })
        val pad = 24
        val buttonH = 64
        val buttonsY = box.h - 18 - buttonH
        npButtonsTop = buttonsY - 10
        // The bar sits midway: the same gap above it (to the art or the list) as below it (to the buttons).
        val barGap = 22
        val barY = buttonsY - barGap - NP_BAR_H
        val contentBottom = barY - barGap
        // The art fills the room above: its top margin matches the left one, and it ends the same gap
        // above the bar as the buttons are below it.
        val art = (contentBottom - pad).coerceAtMost(box.w * 2 / 5).coerceAtLeast(40)
        val artY = pad
        npArtNote = label("\u266A", art * 2 / 5).apply {
            background = roundedBg(0x33FFFFFF, 14f)
            setTextColor(0xCCFFFFFF.toInt())
        }
        at(npArtNote, pad, artY, art, art)
        npArt = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            outlineProvider = roundedOutline(14f)
            visibility = View.GONE
        }
        at(npArt, pad, artY, art, art)
        val textX = pad + art + 18
        val textW = box.w - textX - pad
        // One line each; words too long for it glide to the end and fade back (TextScroller).
        fun line(size: Int, bold: Boolean, color: Int) = label("", size, bold).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setTextColor(color)
            npScrollers[this] = TextScroller(this)
        }
        // Title, artist and source, centred on the art.
        val blockTop = artY + ((art - 102) / 2).coerceAtLeast(0)
        npTitle = line(26, true, Color.WHITE)
        at(npTitle, textX, blockTop, textW, 38)
        npArtist = line(20, false, 0xE6FFFFFF.toInt())
        at(npArtist, textX, blockTop + 44, textW, 30)
        npDetail = line(16, false, 0xB3FFFFFF.toInt())
        at(npDetail, textX, blockTop + 78, textW, 24)
        npInfoViews = listOf(npArt, npArtNote, npTitle, npArtist, npDetail)
        // The playlist: as many rows as fit above the progress line; nothing scrolls.
        // As many rows as fit, ending where the art ends.
        val listH = contentBottom - (pad - 8)
        npQueueRows = listH / NP_ROW_H
        val listY = contentBottom - npQueueRows * NP_ROW_H
        npQueueList = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
        }
        at(npQueueList, pad - 8, listY, box.w - 2 * pad + 16, npQueueRows * NP_ROW_H)
        npQueueEmpty = label(getString(R.string.np_queue_empty), 18).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setTextColor(0xB3FFFFFF.toInt())
            maxLines = 3
            visibility = View.GONE
        }
        at(npQueueEmpty, pad, listY, box.w - 2 * pad, npQueueRows * NP_ROW_H)
        npQueueButton = ImageView(context).apply {
            setImageResource(R.drawable.ic_np_queue)
            contentDescription = getString(R.string.np_queue)
            scaleType = ImageView.ScaleType.FIT_CENTER
            setPadding(10, 10, 10, 10)
            setOnClickListener {
                lastInteractionMs = SystemClock.elapsedRealtime()
                toggleQueue()
            }
        }
        // Elapsed time left of the bar, the track's length right of it.
        val timeW = 46
        fun time(gravity: Int) = label("", 14).apply {
            this.gravity = gravity or Gravity.CENTER_VERTICAL
            maxLines = 1
            setTextColor(0xB3FFFFFF.toInt())
        }
        npElapsed = time(Gravity.START)
        at(npElapsed, pad, barY + 3 - 12, timeW, 24)
        npLength = time(Gravity.END)
        at(npLength, box.w - pad - timeW, barY + 3 - 12, timeW, 24)
        val barX = pad + timeW + 2
        val barW = box.w - 2 * barX
        npTrack = View(context).apply { background = roundedBg(0x40FFFFFF, 3f) }
        at(npTrack, barX, barY, barW, NP_BAR_H)
        npProgress = View(context).apply { background = roundedBg(Color.WHITE, 3f); pivotX = 0f }
        at(npProgress, barX, barY, barW, NP_BAR_H)
        fun button(icon: Int, label: Int, size: Int, action: () -> Unit) = ImageView(context).apply {
            setImageResource(icon)
            contentDescription = getString(label)
            scaleType = ImageView.ScaleType.FIT_CENTER
            val inset = size / 5
            setPadding(inset, inset, inset, inset)
            setOnClickListener {
                lastInteractionMs = SystemClock.elapsedRealtime()
                // Binder calls to the Bluetooth app: off the main thread.
                uiScope.launch(Dispatchers.IO) { runCatching(action) }
            }
        }
        val small = 56
        val gap = 28
        val mid = box.w / 2
        at(button(R.drawable.ic_np_previous, R.string.np_previous, small) { BluetoothMusic.previous() },
            mid - buttonH / 2 - gap - small, buttonsY + (buttonH - small) / 2, small, small)
        npPlay = button(R.drawable.ic_np_play, R.string.np_play, buttonH) { BluetoothMusic.togglePlay() }.apply {
            background = roundedBg(0x33FFFFFF, buttonH / 2f)
        }
        at(npPlay, mid - buttonH / 2, buttonsY, buttonH, buttonH)
        at(button(R.drawable.ic_np_next, R.string.np_next, small) { BluetoothMusic.next() },
            mid + buttonH / 2 + gap, buttonsY + (buttonH - small) / 2, small, small)
        // Up next sits in the same row at its right end: smaller than the other buttons, a secondary control.
        val queueSize = 44
        at(npQueueButton, box.w - pad - queueSize + 6, buttonsY + (buttonH - queueSize) / 2, queueSize, queueSize)
    }

    /** Up next and the track's details trade places with a quick fade. */
    private fun toggleQueue() {
        val upper = npInfoViews + npQueueList + npQueueEmpty
        val leaving = upper.filter { it.visibility == View.VISIBLE }
        leaving.forEach { it.animate().alpha(0f).setDuration(NP_FADE_OUT_MS).start() }
        nowPlayingCard.postDelayed({
            npQueueShown = !npQueueShown
            bindNowPlaying()
            val coming = upper.filter { it.visibility == View.VISIBLE }
            leaving.filter { it !in coming }.forEach { it.animate().cancel(); it.alpha = 1f }
            coming.forEach { it.animate().cancel(); it.alpha = 0f; it.animate().alpha(1f).setDuration(NP_FADE_IN_MS).start() }
        }, NP_FADE_OUT_MS)
    }

    /** New words start from the beginning, once laid out. */
    private fun TextView.restartScroll() = post { npScrollers[this]?.restart() }

    /** Fills the now-playing card from the phone's music; a second's tick moves its time on. */
    private fun bindNowPlaying() {
        if (!::nowPlayingCard.isInitialized) return
        val s = BluetoothMusic.state.value
        val now = SystemClock.elapsedRealtime()
        if (npQueueShown && now - lastInteractionMs > SIDE_LOOK_MS) npQueueShown = false
        bindQueue(s)
        // Between tracks the phone may send no title for a moment: keep the last one meanwhile.
        s.title?.takeIf { it.isNotBlank() }?.let { npTitleAt = now }
        val title = s.title?.takeIf { it.isNotBlank() }
            ?: npTitle.text.toString().takeIf { s.active && it.isNotEmpty() && now - npTitleAt < NP_TITLE_GAP_MS }
            ?: getString(R.string.np_idle)
        if (npTitle.text.toString() != title) { npTitle.text = title; npTitle.restartScroll() }
        // Up next needs the playing track in the phone's queue: an iPhone may send another playlist
        // than the one playing. Without it, no button.
        val hasQueue = BluetoothMusicModel.currentIndex(s.queue, s.activeQueueId, s.title, s.artist) != null
        if (!hasQueue) npQueueShown = false
        npQueueButton.visibility = if (hasQueue) View.VISIBLE else View.GONE
        val artist = s.artist ?: s.album
        if (npArtist.text.toString() != artist.orEmpty()) { npArtist.text = artist.orEmpty(); npArtist.restartScroll() }
        if (!npQueueShown) npArtist.visibility = if (artist.isNullOrBlank()) View.INVISIBLE else View.VISIBLE
        // Setting the same text again would restart the scrolling every second.
        val device = s.device.orEmpty()
        if (npDetail.text.toString() != device) { npDetail.text = device; npDetail.restartScroll() }
        val pos = BluetoothMusicModel.position(s, now)
        val dur = s.durationMs?.takeIf { it > 0L }
        val known = pos != null && dur != null
        npTrack.visibility = if (known) View.VISIBLE else View.INVISIBLE
        npProgress.visibility = npTrack.visibility
        if (known) npProgress.scaleX = (pos!!.toFloat() / dur!!).coerceIn(0f, 1f)
        npElapsed.text = pos?.let { BluetoothMusicModel.clock(it) }.orEmpty()
        npLength.text = dur?.takeIf { known }?.let { BluetoothMusicModel.clock(it) }.orEmpty()
        val playing = s.playback == "playing" || s.playback == "buffering"
        val icon = if (playing) R.drawable.ic_np_pause else R.drawable.ic_np_play
        if (npPlay.tag != icon) {
            npPlay.tag = icon
            npPlay.setImageResource(icon)
            npPlay.contentDescription = getString(if (playing) R.string.np_pause else R.string.np_play)
        }
        val art = BluetoothMusic.art.value
        if (npArt.drawable.let { (it as? android.graphics.drawable.BitmapDrawable)?.bitmap } !== art) npArt.setImageBitmap(art)
        npArt.visibility = if (npQueueShown) View.INVISIBLE else if (art != null) View.VISIBLE else View.GONE
        npArtNote.visibility = if (npQueueShown) View.INVISIBLE else if (art != null) View.GONE else View.VISIBLE
    }

    /** Shows the playlist or the track's details, and fills the playlist rows that fit. */
    private fun bindQueue(s: io.github.muserooms.service.BluetoothMusicState) {
        val shown = npQueueShown
        npQueueButton.background = if (shown) roundedBg(0x33FFFFFF, 22f) else null
        npInfoViews.forEach { v ->
            // Art and its placeholder are chosen in bindNowPlaying; here they are only hidden.
            if (shown) v.visibility = View.INVISIBLE else if (v !== npArt && v !== npArtNote) v.visibility = View.VISIBLE
        }
        if (!shown) {
            npQueueList.visibility = View.GONE
            npQueueEmpty.visibility = View.GONE
            npArtist.visibility = if ((s.artist ?: s.album).isNullOrBlank()) View.INVISIBLE else View.VISIBLE
            // Opened again later, the list is built afresh without a glide.
            npQueueKey = ""
            npQueueCurrent = null
            return
        }
        val queue = s.queue
        val current = BluetoothMusicModel.currentIndex(queue, s.activeQueueId, s.title, s.artist)
        val slots = BluetoothMusicModel.queueWindow(queue.size, current, npQueueRows)
        // Up next only; at the end of the playlist, a line says nothing follows.
        val nothingNext = slots.all { it == null }
        npQueueEmpty.text = getString(if (queue.isEmpty()) R.string.np_queue_empty else R.string.np_queue_end)
        npQueueEmpty.visibility = if (nothingNext) View.VISIBLE else View.GONE
        npQueueList.visibility = if (nothingNext) View.GONE else View.VISIBLE
        val key = slots.joinToString("|") { i -> if (i == null) "-" else "${queue[i].title}\u0000${queue[i].artist}" } + "#$current"
        if (key == npQueueKey) return
        // A step to the next or previous track glides the list one row; anything else redraws it.
        val before = npQueueCurrent
        val step = if (npQueueKey.isNotEmpty() && before != null && current != null) current - before else 0
        npQueueKey = key
        npQueueCurrent = current
        npQueueGlide?.cancel()
        npQueueList.removeAllViews()
        fun slot(i: Int) = i.takeIf { it in queue.indices }
        val rows = when (step) {
            // The track now playing was the top row: it comes along and slides out above.
            1 -> listOf(current?.let { slot(it) }) + slots
            // Going back, the row leaving at the bottom comes along and slides out below.
            -1 -> slots + listOf(current?.let { slot(it + 1 + npQueueRows) })
            else -> slots
        }
        for (i in rows) npQueueList.addView(queueRow(queue, i),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, NP_ROW_H))
        if (step != 1 && step != -1) return
        val from = if (step == 1) 0f else -NP_ROW_H.toFloat()
        val to = if (step == 1) -NP_ROW_H.toFloat() else 0f
        fun place(y: Float) { for (c in 0 until npQueueList.childCount) npQueueList.getChildAt(c).translationY = y }
        place(from)
        npQueueGlide = android.animation.ValueAnimator.ofFloat(from, to).apply {
            duration = 360L
            interpolator = android.view.animation.DecelerateInterpolator(1.6f)
            addUpdateListener { place(it.animatedValue as Float) }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    // Drop the row that slid out; the rest sit in place.
                    if (npQueueList.childCount > npQueueRows) npQueueList.removeViewAt(if (step == 1) 0 else npQueueList.childCount - 1)
                    place(0f)
                    npQueueGlide = null
                }
            })
            start()
        }
    }

    /** One playlist row: the title with the artist dimmed; null is an empty row. */
    private fun queueRow(queue: List<io.github.muserooms.service.QueueEntry>, i: Int?): View {
        if (i == null) return View(this)
        val e = queue[i]
        val text = android.text.SpannableStringBuilder(e.title)
        e.artist?.takeIf { it.isNotBlank() }?.let { a ->
            val start = text.length
            text.append("  ").append(a)
            text.setSpan(android.text.style.ForegroundColorSpan(0x99FFFFFF.toInt()), start, text.length, 0)
        }
        return label("", 18).apply {
            this.text = text
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(12, 0, 12, 0)
            setOnClickListener {
                lastInteractionMs = SystemClock.elapsedRealtime()
                val index = i + 1
                // A binder call to the Bluetooth app: off the main thread.
                uiScope.launch(Dispatchers.IO) {
                    runCatching { BluetoothMusic.execute("media.play_item", org.json.JSONObject().put("index", index)) }
                }
            }
        }
    }

    private var memoText = ""
    private var memoCache: Widget? = null

    /**
     * The note Muse pinned with display.card, as a card in the widget stack: a small page
     * written to the cache, in the widgets' translucent style, its text shrunk to fit.
     */
    private fun memoWidget(): Widget? {
        val text = MuseRoomsRuntime.state.value.pinnedNotice.trim()
        if (text.isEmpty()) { memoText = ""; memoCache = null; return null }
        if (text == memoText && memoCache != null) return memoCache
        val esc = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>")
        val f = java.io.File(cacheDir, "memo-widget.html")
        f.writeText(MEMO_PAGE.replace("{{TEXT}}", esc))
        memoText = text
        memoCache = Widget(MEMO_NAME, f, html = true, from = null, to = null, stamp = text.hashCode().toLong())
        return memoCache
    }

    /** Flips the shown widget to the next (1) or previous (-1) one on its side, with a short slide. */
    private fun flipStack(dir: Int) {
        val cur = widgetShown ?: return
        val list = stackFor(cur.right)
        if (list.size < 2) return
        val i = list.indexOfFirst { it.name == cur.name }.coerceAtLeast(0)
        val next = list[(i + dir + list.size) % list.size]
        stackPick = next.name
        lastInteractionMs = SystemClock.elapsedRealtime()
        val shift = 36f * dir
        widgetCard.animate().cancel()
        widgetCard.animate().translationY(-shift).alpha(0f).setDuration(150L)
            .setInterpolator(android.view.animation.AccelerateInterpolator()).withEndAction {
                updateWidget()
                widgetCard.translationY = shift
                widgetCard.animate().translationY(0f).alpha(1f).setDuration(280L)
                    .setInterpolator(android.view.animation.DecelerateInterpolator(1.5f)).withEndAction(null).start()
            }.start()
    }

    /** Small dots beside the card, one per widget on its side, when there is more than one. */
    private fun updateStackDots(shown: Widget?) {
        val list = shown?.let { stackFor(it.right) } ?: emptyList()
        if (list.size < 2) { stackDots.visibility = View.GONE; return }
        val lp = widgetCard.layoutParams as FrameLayout.LayoutParams
        (stackDots.layoutParams as FrameLayout.LayoutParams).apply {
            leftMargin = lp.leftMargin + lp.width + 4; topMargin = lp.topMargin; height = lp.height
        }.also { stackDots.layoutParams = it }
        if (stackDots.childCount != list.size) {
            stackDots.removeAllViews()
            repeat(list.size) {
                stackDots.addView(View(this).apply { background = roundedBg(Color.WHITE, 4f); elevation = 3f },
                    LinearLayout.LayoutParams(8, 8).apply { setMargins(0, 5, 0, 5) })
            }
        }
        val at = list.indexOfFirst { it.name == shown?.name }
        for (k in 0 until stackDots.childCount) stackDots.getChildAt(k).alpha = if (k == at) 1f else 0.5f
        stackDots.visibility = if (widgetCardShown) View.VISIBLE else View.GONE
    }

    private var widgetCardShown = false
    /** The side the owner tapped to look at (true: right), or null for the usual view. */
    private var sideLook: Boolean? = null
    /** The owner dragged Muse back to the centre: no widget, even one scheduled now, for a while. */
    private var centreLook = false
    /** The owner slid Muse left to the talk card: the last conversation, and a tap talks. */
    private var talkLook = false
    /** The last conversation's captions, kept in memory only, for the talk card. */
    private var lastTalk = ""
    private lateinit var talkCard: FrameLayout
    private lateinit var talkText: LastTalkView
    private lateinit var talkHint: TextView

    private fun setTalkLook(on: Boolean) {
        if (talkLook == on) return
        talkLook = on
        if (on) {
            talkText.show(emphasiseLatest(lastTalk))
            talkHint.text = getString(R.string.talk_card_hint, MuseRoomsRuntime.state.value.museName.ifBlank { getString(R.string.ring_muse_name) })
            // Alone it stands in the middle, else under the last conversation.
            val alone = lastTalk.isBlank()
            talkHint.gravity = if (alone) Gravity.CENTER else Gravity.CENTER_VERTICAL or Gravity.START
            (talkHint.layoutParams as FrameLayout.LayoutParams).let { lp ->
                lp.gravity = if (alone) Gravity.CENTER_VERTICAL else Gravity.BOTTOM
                lp.bottomMargin = if (alone) 0 else 14
                talkHint.layoutParams = lp
            }
            talkCard.translationX = 60f
            talkCard.alpha = 0f
            talkCard.visibility = View.VISIBLE
            talkCard.animate().translationX(0f).alpha(1f).setDuration(520L).setStartDelay(120L)
                .setInterpolator(android.view.animation.DecelerateInterpolator(1.6f)).withEndAction(null).start()
        } else {
            talkCard.animate().translationX(60f).alpha(0f).setDuration(320L).setStartDelay(0L)
                .withEndAction { talkCard.visibility = View.GONE }.start()
            // The clock faded out for the talk card; bring it back, or it stays invisible until the next move.
            if (!chromeMoving) listOf(clockTextView, dateTextView, micState).forEach {
                it.animate().alpha(1f).setDuration(420L).setStartDelay(0L).start()
            }
        }
        applyClockVisibility()
        renderState(MuseRoomsRuntime.state.value)
    }
    private var homeDragging = false
    private var settleUntil = 0L
    /** A swipe has just picked where the scene rests ([RoomView.onSnap] comes before the drag ends). */
    private var snapped = false
    private fun dragSettling() = SystemClock.uptimeMillis() < settleUntil

    // iPhone notices: up to two cards where the clock stands, over the widget's column, newest below.
    private lateinit var noticeLayer: FrameLayout
    private lateinit var noticeStack: FrameLayout
    private val noticeCards = LinkedHashMap<Int, FrameLayout>()
    private var noticesUp = false

    /** Shows [PhoneNotices.shown] on the home screen only, out of the way of a drag, the talk card and a call. */
    private fun renderNotices() {
        if (!::noticeLayer.isInitialized) return
        val st = MuseRoomsRuntime.state.value
        // In a conversation with Muse too: a notice comes first, over the call's side of the screen.
        val home = st.effectiveStage == ScreenStage.STANDBY && !talkLook && !ringShown && !homeDragging
        val allowed = (home || st.effectiveStage == ScreenStage.CALL) &&
            settingsOverlay.visibility != View.VISIBLE && !musePanel.isOpen
        val list = if (allowed) PhoneNotices.shown.value else emptyList()
        val icons = PhoneNotices.icons.value
        val x = if (chromeRight) geo.designW - geo.leftPaneX - geo.paneW else geo.leftPaneX
        (noticeStack.layoutParams as FrameLayout.LayoutParams).let { lp ->
            if (lp.leftMargin != x) { lp.leftMargin = x; noticeStack.layoutParams = lp }
        }
        val step = (NOTICE_H + NOTICE_GAP).toFloat()
        // The first notice over an empty column waits for the scene to pan aside first.
        val panFirst = !noticesUp && list.isNotEmpty() && widgetShown == null
        val delay = if (panFirst) NOTICE_PAN_WAIT_MS else 0L
        // Every card moves as one list scrolling up a row: the same time and the same curve, all at once.
        // Gone from the list: up a row and out. A swiped card has already left.
        noticeCards.keys.filter { uid -> list.none { it.uid == uid } }.forEach { uid ->
            val card = noticeCards.remove(uid)!!
            card.setOnTouchListener(null)
            card.animate().cancel()
            card.animate().translationY(card.translationY - step).alpha(0f).noticeMotion()
                .withEndAction { dropNoticeCard(card) }.start()
        }
        // Oldest on top, the newest under it, nearest the widget; a third pushes the top one out.
        list.reversed().forEachIndexed { i, n ->
            val y = i * step
            val card = noticeCards[n.uid]
            if (card == null) {
                // In from a row below, rising out of the window's lower edge.
                val fresh = buildNoticeCard(n, icons[n.app])
                noticeStack.place(fresh, 0, NOTICE_TOP, geo.paneW, NOTICE_H)
                fresh.translationY = y + step
                fresh.alpha = 0f
                fresh.animate().translationY(y).alpha(1f).noticeMotion().setStartDelay(delay)
                    .withEndAction { refreshGlasses(force = true) }.start()
                noticeCards[n.uid] = fresh
                fresh.post { refreshGlasses() }
            } else {
                if (card.translationY != y && card.tag != NOTICE_DRAGGING) {
                    card.animate().translationY(y).alpha(1f).noticeMotion().withEndAction { refreshGlasses(force = true) }.start()
                }
                icons[n.app]?.let { bmp -> (card.findViewWithTag<ImageView>(NOTICE_ICON))?.let { if (it.drawable == null) showNoticeIcon(it, bmp) } }
            }
        }
        val up = list.isNotEmpty()
        if (noticesUp != up) {
            noticesUp = up
            applyClockVisibility()
            // The scene pans for them, and back after.
            renderState(MuseRoomsRuntime.state.value)
        }
    }

    // A call, the iPhone's or Muse's: Muse steps aside as for a conversation, and its window shows the call.
    // While the iPhone rings Muse plays its ringing loop if it made one.
    private lateinit var ringCard: CallCard
    private val callerPhoto by lazy { CallerPhoto(uiScope, ContactPhotos(this)::of) { renderCallCard(MuseRoomsRuntime.state.value) } }
    /** The call card is up (or on its way out): the clock, widgets and notices stay away meanwhile. */
    private var ringShown = false
    private var ringGoneAt = 0L

    /**
     * The call card has the side of the room: a touch there must not open the talk card behind it, to
     * show when the call ends. A tap meant for the card can land just after it has left, too.
     */
    private fun callHoldsRoom() = ringShown || SystemClock.elapsedRealtime() - ringGoneAt < RING_GONE_MS
    /** The owner closed the call card: it stays away until this call stops ringing. */
    private var ringDismissed = false
    /** Counts the length of the call on the card. */
    private val callTick = Runnable { renderCallCard(MuseRoomsRuntime.state.value) }

    private fun buildCallCard(): CallCard {
        val close = roundButton(R.drawable.ic_close, getString(R.string.cd_close)) {
            ringDismissed = true
            renderCallCard(MuseRoomsRuntime.state.value)
        }
        return CallCard(this, glassW, glassH, markBitmap(Color.WHITE, false), close, ::onCallAction).apply { visibility = View.GONE }
    }

    private fun onCallAction(action: CallAction) {
        val st = MuseRoomsRuntime.state.value
        lastInteractionMs = SystemClock.elapsedRealtime()
        if (st.callFace == null) {
            CallOut.card.value?.let { card ->
                if (action == CallAction.CALL) withOwner(card) { CallOut.answer(card, true) }
                if (action == CallAction.CANCEL) CallOut.answer(card, false)
            }
            if (action == CallAction.ANSWER) MuseRoomsRuntime.answerMuseCall()
            if (action == CallAction.DECLINE) MuseRoomsRuntime.declineMuseCall()
            return
        }
        val phone = MuseRoomsRuntime.echoPhone ?: return
        when (action) {
            CallAction.ANSWER -> phone.line.answer()
            CallAction.DECLINE -> phone.line.decline()
            CallAction.HANG_UP -> {
                phone.line.hangUp()
                if (st.phoneHeld) MuseRoomsRuntime.hangupCall()
            }
            CallAction.BACK -> MuseRoomsRuntime.hangupCall()
            CallAction.TO_PHONE -> phone.line.moveToPhone()
            CallAction.MUTE -> phone.muted = !phone.muted
            CallAction.RECORD -> phone.recording = !phone.recording
            CallAction.MUSE -> MuseRoomsRuntime.talkInPhoneCall()
            CallAction.CALL, CallAction.CANCEL -> Unit  // only before a call
        }
    }

    /** With its bold words. Read once: each reading makes a new text, which would look like a change. */
    private val museUnclearText by lazy { getText(R.string.ring_muse_unclear) }

    /** What the call card shows now, or null. The iPhone comes first, then a call to make, then Muse. */
    private fun callLook(st: MuseRoomsUiState): CallLook? {
        st.callFace?.let { face ->
            // A held call stays on screen while the owner talks to Muse.
            if (st.effectiveStage != ScreenStage.STANDBY && !st.phoneHeld || face is CallFace.Ringing && ringDismissed) return null
            return CallLook.of(face, SystemClock.elapsedRealtime(), st.hardwareMicMuted, st.phoneHeld, st.callRecording) { id, args -> getString(id, *args) }
        }
        CallOut.card.value?.let { return CallLook.callOut(it.callee.name, numberAndKind(it.callee), it.placing) { id -> getString(id) } }
        val connecting = !st.museCalling && st.museConnecting
        if (!st.museCalling && !connecting) return null
        val topic = st.museCallTopic
        // After the message the microphone is open for the answer: the card says so.
        val sub = if (connecting) getString(R.string.ring_muse_connecting)
            else if (st.museUnclear) museUnclearText
            else if (st.callPhase == CallPhase.LISTENING) getString(R.string.ring_muse_listening)
            else if (topic.isNullOrEmpty()) getString(R.string.ring_muse) else getString(R.string.ring_muse_about, topic)
        // The avatar's own name, as the caller.
        return CallLook.muse(st.museName.ifBlank { getString(R.string.ring_muse_name) }, sub, answered = connecting, hint = !connecting && st.museUnclear)
    }

    /** A call begins: what lies over its card goes, or nobody could see who calls, answer or hang up. */
    private fun uncoverCall() {
        if (musePanel.isOpen) SpaceControls.close()
        closeCovers()
    }

    /** The settings, the passcode pad and open questions; a question left like this counts as not answered. */
    private fun closeCovers() {
        closePinPad()
        if (settingsOverlay.visibility == View.VISIBLE) setSettingsShown(false)
        chatDialog?.dismiss()
        shownCards.toList().forEach { it.dismiss() }
    }

    /** Shows the call card while there is a call, and takes it away after. */
    private fun renderCallCard(st: MuseRoomsUiState) {
        if (!::ringCard.isInitialized) return
        if (st.callFace !is CallFace.Ringing) ringDismissed = false
        when (callArrival.follow(st.callFace)) {
            CallArrival.Step.COMES -> { wakeForPhone(); rootFrame.post { uncoverCall() } }
            // A widget's question may have waited for the call to end.
            CallArrival.Step.ENDS -> rootFrame.post { askWidgetHosts() }
            CallArrival.Step.NONE -> Unit
        }
        if (st.callFace == null) restAfterPhone()
        val look = callLook(st)
        // Muse calling wakes the screen from rest, as a ringing phone would.
        if (look != null && st.callFace == null && st.resting) {
            autoDimmed = false
            lastInteractionMs = SystemClock.elapsedRealtime()
            MuseRoomsRuntime.setResting(false)
        }
        callerPhoto.follow(st.callFace?.caller ?: CallOut.card.value?.callee?.let { PhoneCaller(it.name, number = it.number) })
        look?.let { ringCard.show(it, if (it.icon == CallLook.Icon.MUSE) loadedStillBitmap else callerPhoto.bitmap) }
        ringCard.removeCallbacks(callTick)
        (st.callFace as? CallFace.Talking)?.let {
            ringCard.postDelayed(callTick, 1_000L - (SystemClock.elapsedRealtime() - it.since) % 1_000L)
        }
        val want = look != null
        if (want == ringShown) return
        ringShown = want
        if (!want) ringGoneAt = SystemClock.elapsedRealtime()
        if (want) {
            if (talkLook) setTalkLook(false)
            // In from the right as the talk card comes, while Muse slides over to the left.
            ringCard.translationX = SIDE_CARD_SHIFT_PX
            ringCard.alpha = 0f
            ringCard.visibility = View.VISIBLE
            ringCard.animate().translationX(0f).alpha(1f).setDuration(SIDE_CARD_IN_MS).setStartDelay(SIDE_CARD_IN_DELAY_MS)
                .setInterpolator(android.view.animation.DecelerateInterpolator(1.6f)).withEndAction(null).start()
            ringCard.arrive(SIDE_CARD_IN_DELAY_MS + 80L)
        } else {
            ringCard.animate().translationX(SIDE_CARD_SHIFT_PX).alpha(0f).setDuration(SIDE_CARD_OUT_MS).setStartDelay(0L)
                .setInterpolator(android.view.animation.AccelerateDecelerateInterpolator())
                .withEndAction { ringCard.visibility = View.GONE; ringCard.rest() }.start()
        }
        applyClockVisibility()
        updateWidget()
        renderNotices()
        renderState(MuseRoomsRuntime.state.value)
    }

    /** The one motion every notice card shares. */
    private fun android.view.ViewPropertyAnimator.noticeMotion() =
        setDuration(NOTICE_MOVE_MS).setStartDelay(0L).setInterpolator(NOTICE_EASE)

    private fun dropNoticeCard(card: FrameLayout) {
        noticeStack.removeView(card)
        glasses.removeAll { it.host === card }
    }

    private fun showNoticeIcon(view: ImageView, bmp: Bitmap) {
        view.setImageBitmap(bmp)
        (view.parent as? View)?.background = null
        ((view.parent as? android.view.ViewGroup)?.findViewWithTag<View>(NOTICE_LETTER))?.visibility = View.GONE
    }

    /** A rounded square like the phone's own icons; the initial on the app's colour until its icon loads. */
    private fun appBadge(app: String, name: String, icon: Bitmap?, letterSize: Int, radius: Float): FrameLayout {
        val badge = FrameLayout(this).apply {
            clipToOutline = true
            outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, radius)
            }
            background = roundedBg(noticeColor(app), radius)
        }
        badge.addView(label(name.take(1).uppercase(), letterSize, true).apply { tag = NOTICE_LETTER },
            FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        val image = ImageView(this).apply { scaleType = ImageView.ScaleType.CENTER_CROP; tag = NOTICE_ICON }
        badge.addView(image, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        icon?.let { showNoticeIcon(image, it) }
        return badge
    }

    /** One notice: the app's icon (or its initial), the title, the first line of the message, and "now". */
    private fun buildNoticeCard(n: PhoneNotice, icon: Bitmap?): FrameLayout {
        val card = FrameLayout(this).frosted(CARD_RADIUS, NOTICE_GLASS_TINT)
        val row = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding((NOTICE_H - 44) / 2, 0, 20, 0)
        }
        val name = n.appName.ifEmpty { n.app.substringAfterLast('.') }
        row.addView(appBadge(n.app, name, icon, 22, 10f), LinearLayout.LayoutParams(44, 44))
        val text = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
        // On one baseline, so the small "now" sits level with the title's letters.
        val top = LinearLayout(this)
        val title = n.title.ifEmpty { name }
        top.addView(label(title, 18, true).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        top.addView(label(getString(R.string.notice_now), 14).apply {
            setTextColor(0x8CFFFFFF.toInt())
        }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginStart = 10 })
        text.addView(top, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        if (n.message.isNotEmpty()) {
            text.addView(label(n.message, 16).apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setTextColor(0xD9FFFFFF.toInt())
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = 3 })
        }
        // The icon has the same space on all four sides: above and below it, before it, and up to the text.
        row.addView(text, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = (NOTICE_H - 44) / 2 })
        card.addView(row, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        card.setOnTouchListener(noticeSwipe(n.uid))
        return card
    }

    /** A swipe up puts a notice away, as on a phone; a short or downward drag springs back. A tap does nothing. */
    private fun noticeSwipe(uid: Int): View.OnTouchListener {
        var startY = 0f
        var baseY = 0f
        var tracker: android.view.VelocityTracker? = null
        return View.OnTouchListener { v, ev ->
            lastInteractionMs = SystemClock.elapsedRealtime()
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    v.animate().cancel()
                    v.tag = NOTICE_DRAGGING
                    startY = ev.rawY
                    baseY = v.translationY
                    tracker = android.view.VelocityTracker.obtain().apply { addMovement(ev) }
                }
                MotionEvent.ACTION_MOVE -> {
                    tracker?.addMovement(ev)
                    // Upward only; a pull down barely moves, so it reads as held in place.
                    val dy = (ev.rawY - startY) / geo.scale
                    v.translationY = baseY + if (dy < 0) dy else dy * 0.15f
                    if (dy < 0) v.alpha = (1f + dy / (NOTICE_H * 1.5f)).coerceIn(0.2f, 1f)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    tracker?.addMovement(ev)
                    tracker?.computeCurrentVelocity(1000)
                    val vy = tracker?.yVelocity ?: 0f
                    tracker?.recycle(); tracker = null
                    v.tag = null
                    val dy = (ev.rawY - startY) / geo.scale
                    if (ev.actionMasked == MotionEvent.ACTION_UP && (dy < -NOTICE_H * 0.35f || (dy < -12f && vy < -600f))) {
                        noticeCards.remove(uid)
                        v.setOnTouchListener(null)
                        // On up and out from where the finger let go; a quick flick leaves sooner.
                        v.animate().translationY(-(NOTICE_TOP + NOTICE_H).toFloat()).alpha(0f)
                            .setDuration(if (vy < -1500f) 180L else 260L).setStartDelay(0L)
                            .setInterpolator(android.view.animation.DecelerateInterpolator(1.2f))
                            .withEndAction { dropNoticeCard(v as FrameLayout) }.start()
                        PhoneNotices.remove(uid)
                    } else {
                        v.animate().translationY(baseY).alpha(1f).noticeMotion().start()
                        // A notice that came while it was held moved the others: this one goes to its place now.
                        renderNotices()
                    }
                }
            }
            true
        }
    }

    /** A steady colour per app for the initial, before or without its icon. */
    private fun noticeColor(app: String): Int = NOTICE_COLORS[(app.hashCode() and 0x7fffffff) % NOTICE_COLORS.size]

    /** While the owner drags the scene, the clock and the widget step aside; they come back once it rests. */
    private fun hideHomeForDrag(on: Boolean) {
        homeDragging = on
        renderNotices()
        val chrome = listOf(clockTextView, dateTextView, micState)
        if (on) {
            chrome.forEach { it.animate().cancel(); it.animate().alpha(0f).setDuration(160L).setStartDelay(0L).start() }
            // The widget goes away outright once a drag starts; where the scene comes to rest
            // decides what shows next, and it comes in fresh.
            showWidgetCard(false)
            stackDots.visibility = View.GONE
            return
        }
        // A swipe that came to a stop shows its widget now, in step with the talk card on the other side.
        if (snapped) {
            snapped = false
            settleUntil = 0L
            updateWidget()
        } else {
            settleUntil = SystemClock.uptimeMillis() + 480L
        }
        // After the slide settles; a side change moves the clock on its own fade.
        clockTextView.postDelayed({
            if (homeDragging) return@postDelayed
            if (!chromeMoving && !talkLook) chrome.forEach { it.animate().alpha(1f).setDuration(420L).setStartDelay(0L).start() }
            updateWidget()
            refreshGlasses(force = true)
        }, 520L)
    }

    /**
     * Frosted glass behind a card over the room: a tiny copy of the part of the scene behind it,
     * scaled back up (bilinear), under a tint. Every card on the room gets one ([frosted]).
     */
    private class Glass(val host: View, val image: ImageView) {
        var key: Any? = null
        /** Shown at the last refresh: a card that has just appeared needs new glass at once. */
        var wasShown = false
    }
    private val glasses = mutableListOf<Glass>()
    private var glassAtMs = 0L

    /** Puts frosted glass under this card's children, with [tint] over it and corners of [radius]. */
    private fun FrameLayout.frosted(radius: Float, tint: Int): FrameLayout {
        clipToOutline = true
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, radius)
        }
        background = null
        val image = ImageView(context).apply { scaleType = ImageView.ScaleType.FIT_XY }
        addView(image, 0, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        addView(View(context).apply { setBackgroundColor(tint) }, 1, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        glasses += Glass(this, image)
        return this
    }

    /** Renews the glass of every card on screen; a still scene that has not moved keeps its glass. */
    private fun refreshGlasses(force: Boolean = false) {
        val now = SystemClock.uptimeMillis()
        val shown = glasses.filter { it.host.isShown && it.host.width > 0 }
        val appeared = shown.filter { !it.wasShown }
        glasses.forEach { it.wasShown = it in shown }
        // Glass left from the last time a card was up shows an old frame: renew it as the card appears.
        appeared.forEach { it.key = null }
        if (!force && appeared.isEmpty() && now - glassAtMs < 250L) return
        if (shown.isEmpty() || room.width <= 0 || room.height <= 0) return
        glassAtMs = now
        val look = room.lookKey
        val sw = 96
        val sh = (sw * room.height / room.width).coerceAtLeast(2)
        val origin = IntArray(2).also { room.getLocationOnScreen(it) }
        val at = IntArray(2)
        var small: Bitmap? = null
        for (g in shown) {
            g.host.getLocationOnScreen(at)
            val box = glassBox(at[0] - origin[0], at[1] - origin[1], g.host.width * geo.scale, g.host.height * geo.scale,
                room.width, room.height, sw, sh) ?: continue
            val key = look?.let { it to box }
            if (key != null && key == g.key && g.image.drawable != null) continue
            val snap = small ?: room.snapshot(sw, sh)?.also { small = it } ?: return
            val part = Bitmap.createBitmap(snap, box.left, box.top, box.width, box.height)
            // Down to a few pixels; the FIT_XY image view scales it back up with bilinear smoothing.
            g.image.setImageBitmap(Bitmap.createScaledBitmap(part, (box.width / 3).coerceAtLeast(2), (box.height / 3).coerceAtLeast(2), true))
            if (part !== snap) part.recycle()
            g.key = key
        }
        small?.recycle()
    }

    /** The microphone is off while Muse speaks, so a tap on the screen is how to cut in. */
    private fun interruptIfSpeaking() {
        if (MuseRoomsRuntime.state.value.callPhase == CallPhase.SPEAKING) MuseRoomsRuntime.bargeInCall()
    }

    /**
     * A tap on Muse starts a call; a tap to either side pans the camera to that side's
     * widget, and a second tap there (or a minute untouched) brings the view back.
     */
    private fun onRoomTap(x: Float) {
        lastInteractionMs = SystemClock.elapsedRealtime()
        val st = MuseRoomsRuntime.state.value
        if (st.effectiveStage == ScreenStage.CALL && callEngaged) {
            interruptIfSpeaking()
            return
        }
        if (st.effectiveStage == ScreenStage.CALL && !callEngaged) {
            callEngaged = true
            renderState(st)
            return
        }
        if (st.effectiveStage != ScreenStage.STANDBY) return
        val (l, r) = room.characterSpan()
        if (x in l..r) {
            room.performClick()
            return
        }
        if (callHoldsRoom()) return
        val right = x > r
        // The right is the talk card unless a right widget is up; a tap on the other side leaves it.
        if (talkLook || (right && WidgetControls.forSide(true, System.currentTimeMillis(), java.time.LocalTime.now()) == null)) {
            sideLook = null
            centreLook = talkLook
            setTalkLook(!talkLook && right)
            updateWidget()
            return
        }
        sideLook = when {
            sideLook == right -> null // a second tap on the same side brings the view back
            (if (right) WidgetControls.forSide(true, System.currentTimeMillis(), java.time.LocalTime.now())
            else leftWidget(System.currentTimeMillis(), java.time.LocalTime.now())) != null -> right
            else -> sideLook
        }
        if (sideLook != null) centreLook = false
        updateWidget()
    }

    /** Which way the shown widget card came in from, so that it leaves the same way. */
    private var widgetOut = 1f
    /** Which way is out for the widget card: +1 for a right widget, -1 for a left one. */
    private fun widgetOutward(): Float {
        widgetShown?.let { return if (it.right) 1f else -1f }
        val lp = widgetCard.layoutParams as FrameLayout.LayoutParams
        val parentW = (widgetCard.parent as? View)?.width?.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels
        return if (lp.leftMargin + lp.width / 2 > parentW / 2) 1f else -1f
    }

    /** The notice at the bottom centre; beside a widget in the middle of the free side, not under the card. */
    private fun placeNotice() {
        val lp = talk.layoutParams as FrameLayout.LayoutParams
        // Centred, so a margin moves it by its whole width: from the screen's middle to the pane's.
        val aside = geo.rightPaneX + geo.paneW / 2 - geo.designW / 2
        val (left, right) = when {
            !widgetCardShown -> 0 to 0
            widgetOutward() > 0f -> 0 to aside
            else -> aside to 0
        }
        if (lp.leftMargin == left && lp.rightMargin == right) return
        lp.leftMargin = left
        lp.rightMargin = right
        talk.layoutParams = lp
        talk.maxWidth = if (widgetCardShown) geo.paneW else NOTICE_MAX_W
        // On the screen already: it fades in at its new place.
        if (fadeTargets[talk] == true && talk.visibility == View.VISIBLE) {
            talk.alpha = 0f
            talk.animate().alpha(1f).setDuration(420L).start()
        }
    }

    /**
     * Like the talk card, the widget card slides in from its own screen edge as it fades in, and
     * slides back out to that edge as it fades out, with the same timing. The stack dots move with it.
     */
    private fun showWidgetCard(show: Boolean) {
        if (show == widgetCardShown) return
        widgetCardShown = show
        if (clock.large || clock.seconds) {
            chromeLaidOut = false
            layoutChrome()
        } else placeDate()
        placeNotice()
        if (show) widgetOut = widgetOutward()
        val shift = SIDE_CARD_SHIFT_PX * widgetOut
        val moving = listOf<View>(widgetCard, stackDots)
        moving.forEach { it.animate().cancel() }
        if (show) {
            moving.forEach { it.translationX = shift }
            widgetCard.alpha = 0f
            widgetCard.scaleX = 1f
            widgetCard.scaleY = 1f
            widgetCard.visibility = View.VISIBLE
            val delay = SIDE_CARD_IN_DELAY_MS
            val ease = android.view.animation.DecelerateInterpolator(1.6f)
            stackDots.animate().translationX(0f).setDuration(SIDE_CARD_IN_MS).setStartDelay(delay).setInterpolator(ease)
                .withEndAction(null).start()
            widgetCard.animate().alpha(1f).translationX(0f).setDuration(SIDE_CARD_IN_MS)
                .setStartDelay(delay).setInterpolator(ease).withEndAction(null).start()
        } else {
            val away = android.view.animation.AccelerateDecelerateInterpolator()
            stackDots.animate().translationX(shift).setDuration(SIDE_CARD_OUT_MS).setStartDelay(0L).setInterpolator(away)
                .withEndAction { stackDots.translationX = 0f }.start()
            widgetCard.animate().alpha(0f).translationX(shift).setDuration(SIDE_CARD_OUT_MS).setStartDelay(0L)
                .setInterpolator(away)
                .withEndAction {
                    widgetCard.visibility = View.GONE
                    widgetCard.translationX = 0f
                    // A hidden page would keep its timers and renderer (tens of MB) alive; drop it.
                    widgetWeb?.let {
                        widgetCard.removeView(it)
                        it.destroy()
                        // The same widget coming back (after a drag) must load its page again.
                        widgetShown = null
                    }
                    widgetWeb = null
                }.start()
        }
    }

    private fun loadWidget(w: Widget) {
        val music = w.name == NOW_PLAYING_NAME
        nowPlayingCard.visibility = if (music) View.VISIBLE else View.GONE
        if (!music) {
            widgetWeb = bindWidget(widgetCard, widgetImage, widgetWeb, w)
            return
        }
        // Drawn natively: put away the page or picture the card showed before.
        widgetWeb?.let { it.loadUrl("about:blank"); it.visibility = View.GONE }
        widgetImage.tag = null
        widgetImage.setImageDrawable(null)
        bindNowPlaying()
    }

    /** Shows [w] in [card]: HTML in a WebView made on first use (returned), a picture in [image]. */
    @android.annotation.SuppressLint("SetJavaScriptEnabled")
    private fun bindWidget(card: FrameLayout, image: ImageView, existing: android.webkit.WebView?, w: Widget): android.webkit.WebView? {
        if (!w.html) {
            existing?.let { it.loadUrl("about:blank"); it.visibility = View.GONE }
            // Decode off the UI thread; drop the result if another widget took the card meanwhile.
            image.tag = w.file to w.stamp
            uiScope.launch {
                val bitmap = withContext(Dispatchers.IO) { Pictures.load(w.file) }
                if (image.tag == (w.file to w.stamp)) image.setImageBitmap(bitmap)
            }
            return existing
        }
        val web = existing ?: android.webkit.WebView(this).also { v ->
            v.setBackgroundColor(Color.TRANSPARENT)
            v.isVerticalScrollBarEnabled = false
            v.isHorizontalScrollBarEnabled = false
            v.settings.javaScriptEnabled = true
            v.settings.domStorageEnabled = true
            v.settings.allowFileAccess = false
            v.settings.allowContentAccess = false
            // Pages are laid out at the card's size in CSS px (see withViewport), then scaled to fit:
            // at this screen's density 1 CSS px would otherwise be 1.22 px and a 448 px page would spill.
            v.settings.useWideViewPort = true
            v.settings.loadWithOverviewMode = true
            v.settings.setSupportZoom(false)
            // WebRTC reaches any address, LAN included, and neither the request hook nor the CSP sees
            // it: remove it in every frame before the page's own code runs.
            if (androidx.webkit.WebViewFeature.isFeatureSupported(androidx.webkit.WebViewFeature.DOCUMENT_START_SCRIPT)) {
                androidx.webkit.WebViewCompat.addDocumentStartJavaScript(v, NO_WEBRTC_JS, setOf("*"))
            }
            v.webViewClient = object : android.webkit.WebViewClient() {
                override fun shouldOverrideUrlLoading(view: android.webkit.WebView, req: android.webkit.WebResourceRequest) = true
                // Each widget has its own origin (https://<hash of its name>.widget.local/), so pages
                // cannot share storage. A zip widget's files are served from its folder there. Other
                // requests go out only to hosts the owner allowed for this widget; the rest are refused.
                override fun shouldInterceptRequest(view: android.webkit.WebView, req: android.webkit.WebResourceRequest): android.webkit.WebResourceResponse? {
                    val page = view.tag as? WidgetPage ?: return blockedResponse()
                    // A single-file page is handed over as data (its main frame comes as data:); leave that alone.
                    if (req.isForMainFrame && req.url.scheme == "data") return null
                    val host = req.url.host.orEmpty()
                    if (host == WIDGET_DOMAIN || host.endsWith(".$WIDGET_DOMAIN")) {
                        if (host != page.host) return blockedResponse()
                        return page.root?.let { widgetFile(it, req.url, page.host, page.allowed) } ?: blockedResponse()
                    }
                    return if (WidgetHosts.allows(page.allowed, req.url.scheme, req.url.host)) null else blockedResponse()
                }
                // Unhandled, Android would stop the whole app with it.
                override fun onRenderProcessGone(view: android.webkit.WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                    android.util.Log.w("MuseRoomsWidget", "the widgets' renderer is gone (crashed: ${detail.didCrash()})")
                    replaceWidgetPage(view)
                    return true
                }
                // A page that cannot load (its files gone) shows nothing rather than the browser's error page.
                override fun onReceivedHttpError(view: android.webkit.WebView, req: android.webkit.WebResourceRequest, res: android.webkit.WebResourceResponse) {
                    android.util.Log.w("MuseRoomsWidget", "Widget request ${req.url.scheme}://${req.url.host}${req.url.path} got HTTP ${res.statusCode}")
                    if (req.isForMainFrame) dropBrokenWidget(view)
                }
                override fun onReceivedError(view: android.webkit.WebView, req: android.webkit.WebResourceRequest, err: android.webkit.WebResourceError) {
                    android.util.Log.w("MuseRoomsWidget", "Widget request ${req.url.scheme}://${req.url.host}${req.url.path} failed: ${err.description}")
                    if (req.isForMainFrame) dropBrokenWidget(view)
                }
            }
            card.addView(v, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }
        image.tag = null
        val host = widgetHost(w.name)
        if (w.bundle) {
            web.tag = WidgetPage(w.file.parentFile, host, w.hosts.reachable)
            web.loadUrl("https://$host/index.html")
        } else {
            web.tag = WidgetPage(null, host, w.hosts.reachable)
            val html = runCatching { w.file.readText() }.getOrDefault("")
            web.loadDataWithBaseURL("https://$host/", withViewport(html, w.hosts.reachable), "text/html", "utf-8", null)
        }
        web.visibility = View.VISIBLE
        image.setImageDrawable(null)
        return web
    }

    private val pageCrashes = PageCrashes()

    /** The widget's page is of no use any more: it goes, and loads again in a new one after a moment. */
    private fun replaceWidgetPage(gone: android.webkit.WebView) {
        val standby = gone === widgetWeb
        val call = gone === callWidgetWeb
        if (standby) widgetWeb = null
        if (call) callWidgetWeb = null
        (gone.parent as? ViewGroup)?.removeView(gone)
        gone.destroy()
        rootFrame.postDelayed({
            if (isDestroyed) return@postDelayed
            if (standby && widgetWeb == null) widgetShown?.takeIf { it.html }?.let(::loadWidget)
            if (call && callWidgetWeb == null) callWidgetShown?.takeIf { it.html }?.let { callWidgetWeb = bindWidget(callWidget, callWidgetImage, null, it) }
        }, pageCrashes.wait(SystemClock.elapsedRealtime()))
    }

    private fun dropBrokenWidget(view: android.webkit.WebView) {
        view.tag = null
        view.visibility = View.INVISIBLE
        view.post { view.loadUrl("about:blank") }
        WidgetControls.refresh()
    }

    /**
     * One file of a zip widget for its page, or null to leave the request alone (other hosts).
     * Paths that climb out of the folder, and missing files, get a 404.
     */
    /** What a widget's WebView may load: its unpacked folder (a zip widget) and the hosts the owner allowed. */
    private data class WidgetPage(val root: java.io.File?, val host: String, val allowed: Set<String>)

    /** A widget's own host under [WIDGET_DOMAIN]: names may hold "_", which a host may not. */
    private fun widgetHost(name: String): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(name.toByteArray())
        return "w" + digest.take(8).joinToString("") { "%02x".format(it) } + ".$WIDGET_DOMAIN"
    }

    private fun blockedResponse() =
        android.webkit.WebResourceResponse("text/plain", "utf-8", 403, "Forbidden", null, java.io.ByteArrayInputStream(ByteArray(0)))

    private fun widgetFile(root: java.io.File, url: android.net.Uri, host: String, allowed: Set<String>): android.webkit.WebResourceResponse? {
        if (url.host != host) return null
        val base = root.canonicalFile
        val rel = (url.path ?: "/").trimStart('/').ifEmpty { "index.html" }
        val f = java.io.File(base, rel).canonicalFile
        if (!f.path.startsWith(base.path + java.io.File.separator) || !f.isFile) {
            return android.webkit.WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null, java.io.ByteArrayInputStream(ByteArray(0)))
        }
        val ext = f.extension.lowercase()
        val mime = when (ext) {
            "js", "mjs" -> "text/javascript"
            "json" -> "application/json"
            "css" -> "text/css"
            "html", "htm" -> "text/html"
            "svg" -> "image/svg+xml"
            else -> android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        }
        val text = mime.startsWith("text/") || mime == "application/json" || mime == "image/svg+xml"
        val body: java.io.InputStream = if (mime == "text/html") {
            java.io.ByteArrayInputStream(withViewport(f.readText(), allowed).toByteArray())
        } else f.inputStream()
        // No caching: data.json changes under the same name.
        return android.webkit.WebResourceResponse(mime, if (text) "utf-8" else null, 200, "OK",
            mapOf("Cache-Control" to "no-store", "Content-Security-Policy" to WidgetHosts.csp(allowed)), body)
    }

    /**
     * Sets a viewport of the widget's width in CSS px, after the doctype (before it would put
     * the page in quirks mode), in place of any the page has. The height follows from the
     * card's shape: 448x280 or 448x360 on a 960x480 screen, as the guide tells Muse.
     */
    private fun withViewport(raw: String, allowed: Set<String> = emptySet()): String {
        // The page's own viewport (often width=device-width) would undo the card size.
        val html = raw.replace(Regex("<meta[^>]*name\\s*=\\s*[\"']?viewport[^>]*>", RegexOption.IGNORE_CASE), "")
        // The policy limits the page to its own files and the allowed hosts, WebSocket included. A
        // policy the page adds itself can only narrow this one.
        // DNS prefetch would look up hosts the policy does not cover. The script removes WebRTC where
        // the WebView cannot add it before the page (an older WebView).
        val meta = "<meta name=\"viewport\" content=\"width=${geo.paneW}, user-scalable=no\">" +
            "<meta http-equiv=\"Content-Security-Policy\" content=\"${WidgetHosts.csp(allowed)}\">" +
            "<meta http-equiv=\"x-dns-prefetch-control\" content=\"off\">" +
            "<script>$NO_WEBRTC_JS</script>"
        val doctype = Regex("^\\s*<!doctype[^>]*>", RegexOption.IGNORE_CASE).find(html)
        return if (doctype != null) html.substring(0, doctype.range.last + 1) + meta + html.substring(doctype.range.last + 1)
        else meta + html
    }

    // In a call, a widget Muse shows takes the left pane, the twin of the conversation card.
    private lateinit var callWidget: FrameLayout
    private lateinit var callWidgetImage: ImageView
    private var callWidgetWeb: android.webkit.WebView? = null
    private var callWidgetShown: Widget? = null
    /** The widget the owner tapped away in this call; it stays away until the call ends. */
    private var callWidgetDismissed: String? = null
    private lateinit var callScrim: View
    private lateinit var cardGlass: FrameLayout

    /** Moves the shared card window with the call's card or the talk card, each frame. */
    private fun followCard() {
        val call = callGlass.isShown
        val ring = !call && ringCard.isShown
        val talk = !call && !ring && talkCard.isShown
        val (alpha, tx, ty) = when {
            call -> Triple(callContainer.alpha * callGlass.alpha, callGlass.translationX, callContainer.translationY)
            ring -> Triple(standbyContainer.alpha * ringCard.alpha, ringCard.translationX, standbyContainer.translationY + ringCard.translationY)
            talk -> Triple(standbyContainer.alpha * talkCard.alpha, talkCard.translationX, standbyContainer.translationY + talkCard.translationY)
            else -> Triple(0f, 0f, 0f)
        }
        val vis = if (call || ring || talk) View.VISIBLE else View.GONE
        if (cardGlass.visibility != vis) {
            cardGlass.visibility = vis
            // Up again: its glass from last time shows an old frame, so renew it now.
            if (vis == View.VISIBLE) cardGlass.post { refreshGlasses() }
        }
        if (cardGlass.alpha != alpha) cardGlass.alpha = alpha
        if (cardGlass.translationX != tx) cardGlass.translationX = tx
        if (cardGlass.translationY != ty) cardGlass.translationY = ty
    }
    private lateinit var hangupBtn: TextView

    /**
     * Two panels side by side: the mark steps away, the room dims, and the hang-up button moves
     * into the conversation card's corner with the captions ending above it.
     */
    /** Set when Muse plays or changes the music during this call. */
    private var musicAskedInCall = false
    private val musicCardAway = Runnable {
        musicAskedInCall = false
        refreshCallWidget()
    }

    private fun refreshCallWidget() =
        updateCallWidget(callEngaged && MuseRoomsRuntime.state.value.let { it.effectiveStage == ScreenStage.CALL && !it.videoCallEnabled })

    /** The player was asked for in a conversation: beside it, also when it had been tapped away. */
    private fun showPlayerInCall() {
        musicAskedInCall = true
        callWidgetDismissed = null
        scheduleMusicCardAway()
        refreshCallWidget()
    }

    /**
     * The music card in a call is a brief look: it slides away after [CALL_MUSIC_CARD_MS], or the time
     * Muse gave. In use it stays at least [atLeast] from the last touch.
     */
    private fun scheduleMusicCardAway(atLeast: Long = 0L) {
        callWidget.removeCallbacks(musicCardAway)
        callWidget.postDelayed(musicCardAway, (BluetoothMusic.askedMs ?: CALL_MUSIC_CARD_MS).coerceAtLeast(atLeast))
    }

    /** The player is what shows beside the conversation. */
    private val playerInCall get() = callWidgetShown?.name == NOW_PLAYING_NAME

    /** A widget in a call slides in from the left edge and slides back out to it; [travel] is how far. */
    private fun slideCallWidget(show: Boolean, travel: Int) {
        if (fadeTargets[callWidget] == show && (callWidget.visibility == View.VISIBLE) == show) return
        fadeTargets[callWidget] = show
        callWidget.animate().cancel()
        if (show) {
            if (callWidget.visibility != View.VISIBLE) {
                callWidget.translationX = -travel.toFloat()
                callWidget.alpha = 1f
                callWidget.visibility = View.VISIBLE
            }
            callWidget.animate().translationX(0f).setDuration(460L)
                .setInterpolator(android.view.animation.DecelerateInterpolator(1.8f)).withEndAction(null).start()
        } else if (callWidget.visibility == View.VISIBLE) {
            callWidget.animate().translationX(-travel.toFloat()).setDuration(300L)
                .setInterpolator(android.view.animation.AccelerateInterpolator(1.6f))
                .withEndAction { callWidget.visibility = View.GONE; callWidget.translationX = 0f }.start()
        }
    }

    /** Puts the now-playing card in [parent]: the standby widget card, or the call's widget slot. */
    private fun moveNowPlayingCard(parent: FrameLayout) {
        if (nowPlayingCard.parent === parent) return
        (nowPlayingCard.parent as? android.view.ViewGroup)?.removeView(nowPlayingCard)
        parent.addView(nowPlayingCard, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        nowPlayingCard.visibility = if (parent === callWidget || widgetShown?.name == NOW_PLAYING_NAME) View.VISIBLE else View.GONE
    }

    private fun setCallWidgetLayout(on: Boolean) {
        callScrim.fadeTo(on, ms = 520L)
        if (on) museMark.visibility = View.GONE  // the next render brings it back when off
    }

    private fun updateCallWidget(inCall: Boolean) {
        // The one flipped to in the stack, if any, so a call does not jump back to another widget.
        if (!inCall) { callWidgetDismissed = null; musicAskedInCall = false }
        // In a call only what Muse shows there (widget.show, or a widget it saves during the call),
        // not the scheduled ones or the memo: those belong to the home screen. The music card shows
        // once Muse plays or changes the music in the call, or shows the player. Its time to be at the
        // front of the home screen does not count here.
        val shown = WidgetControls.shown.value?.takeIf { System.currentTimeMillis() < it.until }
        val music = if (inCall && musicAskedInCall && !musicHidden()) nowPlayingWidget(front = false) else null
        val due = (music ?: if (!inCall || shown == null) null else WidgetControls.widgets.value.firstOrNull { it.name == shown.name })
            ?.takeIf { it.name != callWidgetDismissed }
        val same = due?.name == callWidgetShown?.name && due?.stamp == callWidgetShown?.stamp
        if (same) return
        if ((due != null) != (callWidgetShown != null)) setCallWidgetLayout(due != null)
        callWidgetShown = due
        if (due != null) {
            // Where and how big it is on standby, so it neither moves nor reflows as a call opens.
            val box = geo.widgetBox(due.full)
            callWidget.layoutParams = (callWidget.layoutParams as FrameLayout.LayoutParams).apply {
                width = box.w; height = box.h
                leftMargin = box.x
                topMargin = box.y
            }
            if (due.name == NOW_PLAYING_NAME) {
                // The same card as on standby, moved into the call's slot while it shows there.
                callWidgetWeb?.let { it.loadUrl("about:blank"); it.visibility = View.GONE }
                callWidgetImage.setImageDrawable(null)
                moveNowPlayingCard(callWidget)
                bindNowPlaying()
            } else {
                moveNowPlayingCard(widgetCard)
                callWidgetWeb = bindWidget(callWidget, callWidgetImage, callWidgetWeb, due)
            }
            slideCallWidget(true, box.x + box.w)
            if (due.name == NOW_PLAYING_NAME) scheduleMusicCardAway()
        } else {
            slideCallWidget(false, callWidget.left + callWidget.width)
            callWidget.postDelayed({
                if (callWidgetShown == null) {
                    moveNowPlayingCard(widgetCard)
                    callWidgetWeb?.let { callWidget.removeView(it); it.destroy() }
                    callWidgetWeb = null
                    callWidgetImage.setImageDrawable(null)
                }
            }, 420L)
        }
    }

    /**
     * Muse's newest reply, and anything the user said after it, reads bright; older paragraphs dim.
     * What the user said is a step smaller and quieter than Muse's replies.
     */
    private fun emphasiseLatest(text: String): CharSequence {
        val parts = text.split("\n\n")
        val current = parts.indexOfLast { !it.startsWith(USER_LINE) }.coerceAtLeast(0)
        val out = android.text.SpannableStringBuilder()
        val flag = android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
        parts.forEachIndexed { i, raw ->
            if (i > 0) {
                val gap = out.length
                out.append("\n\n")
                // The blank line between paragraphs is a half-height gap, not a full empty line.
                out.setSpan(android.text.style.RelativeSizeSpan(0.45f), gap + 1, gap + 2, flag)
            }
            val user = raw.startsWith(USER_LINE)
            val start = out.length
            out.append(if (user) raw.substring(1) else raw)
            val end = out.length
            if (end == start) return@forEachIndexed
            val latest = i >= current
            val colour = when {
                user && latest -> 0xB3FFFFFF.toInt()
                user -> 0x59FFFFFF
                latest -> null
                else -> 0x73FFFFFF
            }
            colour?.let { out.setSpan(android.text.style.ForegroundColorSpan(it), start, end, flag) }
            if (user) out.setSpan(android.text.style.RelativeSizeSpan(0.85f), start, end, flag)
        }
        return out
    }

    /** Nudges the clock and buttons by a few pixels each minute so nothing burns in. */
    private fun driftChrome() {
        if (System.currentTimeMillis() / 1000 % 60 != 0L) return
        val shifts = listOf(0f to 0f, 3f to -2f, -2f to 3f, 2f to 2f, -3f to -3f)
        chromeDrift = (chromeDrift + 1) % shifts.size
        val (x, y) = shifts[chromeDrift]
        // Slowly, never a jump: a sideways step of a few pixels reads as the screen jerking.
        standbyContainer.animate().translationX(x).setDuration(2000).setStartDelay(0L).start()
        // The notices sit outside the standby layout, over the widget column: they move with it.
        if (::noticeLayer.isInitialized) noticeLayer.animate().translationX(x).setDuration(2000).setStartDelay(0L).start()
        dateTextView.animate().translationY(y).setDuration(2000).start()
        clockTextView.animate().translationY(y).setDuration(2000).start()
    }

    /** Fades [this] in or out once per change of target, like a polished product would. */
    private fun View.fadeTo(show: Boolean, ms: Long = 420L, rise: Float = 0f) {
        if (fadeTargets[this] == show && (visibility == View.VISIBLE) == show) return
        fadeTargets[this] = show
        animate().cancel()
        if (show) {
            if (visibility != View.VISIBLE) {
                alpha = 0f
                translationY = rise
                visibility = View.VISIBLE
            }
            animate().alpha(1f).translationY(0f).setDuration(ms)
                .setInterpolator(android.view.animation.DecelerateInterpolator(1.5f)).withEndAction(null).start()
        } else if (visibility == View.VISIBLE) {
            animate().alpha(0f).translationY(-rise).setDuration(ms * 2 / 3)
                .setInterpolator(android.view.animation.AccelerateInterpolator())
                .withEndAction { visibility = View.GONE; translationY = 0f }.start()
        }
    }

    private var cardShown = false
    /** When a tap on the talk card started a call, so its card turns into the call's card in place. */
    private var callFromTalkMs = 0L

    /**
     * The conversation card slides in from the right as a call starts and back out as it ends,
     * under the call layer's own fade. The card, its captions and button move as one; the hang-up button stays put.
     */
    private fun slideCallCard(show: Boolean) {
        if (cardShown == show) return
        cardShown = show
        val parts = listOf<View>(callGlass, captionScrollView, callHeaderText, jumpLatestBtn)
        val shift = CARD_SLIDE_PX.toFloat()
        for (v in parts) {
            v.animate().cancel()
            if (show) {
                v.translationX = shift
                v.animate().translationX(0f).setDuration(CARD_SLIDE_MS)
                    .setInterpolator(android.view.animation.PathInterpolator(0.2f, 0f, 0f, 1f)).start()
            } else {
                v.animate().translationX(shift).setDuration(CARD_SLIDE_MS * 2 / 3)
                    .setInterpolator(android.view.animation.AccelerateInterpolator(1.5f))
                    .withEndAction { v.translationX = 0f }.start()
            }
        }
    }

    // The call sits on top of the room: Muse stays at the left, and a soft gradient carries the captions.
    private fun buildCallLayout() = FrameLayout(this).apply {
        visibility = View.GONE
        // As Siri does it: Muse stays clear on the left, and the conversation floats on a
        // frosted glass card on the right (a blurred copy of the scene under a translucent tint).
        // Clear: it only marks where the card is and how it moves; the card itself is [cardGlass],
        // the one window the talk card and the call share.
        callGlass = FrameLayout(context)
        place(callGlass, glassX, glassY, glassW, glassH)
        // With a widget beside the captions, the room behind steps back (under the card, in the root).
        callScrim = View(context).apply {
            visibility = View.GONE
            setBackgroundColor(0x80000000.toInt())
        }
        // A page takes no touches: a tap anywhere on it closes it for the rest of the call. The player's
        // buttons work as on the home screen; a tap beside them closes it, but not one in their row,
        // which is a button just missed.
        callWidget = object : FrameLayout(context) {
            var missedButton = false
            override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
                if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                    missedButton = playerInCall && ev.y >= npButtonsTop
                    if (playerInCall) scheduleMusicCardAway(CALL_MUSIC_TOUCHED_MS)
                }
                return super.dispatchTouchEvent(ev)
            }
            override fun onInterceptTouchEvent(ev: MotionEvent) = !playerInCall
            override fun performClick() = missedButton || super.performClick()
        }.apply {
            setOnClickListener {
                val w = callWidgetShown ?: return@setOnClickListener
                callWidgetDismissed = w.name
                if (w.name == NOW_PLAYING_NAME && npFromCall) npFrontUntil = 0L
                if (WidgetControls.shown.value?.name == w.name) WidgetControls.hideShown()
                updateCallWidget(true)
            }
            visibility = View.GONE
            frosted(CARD_RADIUS, WIDGET_GLASS_TINT)
        }
        callWidgetImage = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
        callWidget.addView(callWidgetImage, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        // The mirror of the conversation card about the centre line.
        place(callWidget, geo.designW - glassX - glassW, glassY, glassW, glassH)
        // Only Muse's mark, at the top left on Muse's side; the right column is all captions.
        val orb = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            gradientType = GradientDrawable.RADIAL_GRADIENT
            gradientRadius = 396f
            setGradientCenter(.65f, .28f)
            colors = intArrayOf(0xFFD3FFF7.toInt(), 0xFF47C9D6.toInt(), 0xFF6158C7.toInt(), 0xFFFFABAF.toInt())
        }
        callBodyFrame = FrameLayout(context).apply {
            outlineProvider = roundedOutline(210f)
            clipToOutline = true
            visibility = View.GONE
        }
        // In the left pane, centred on the height (30, 30 at 960x480).
        place(callBodyFrame, widgetX + 8 + (glassW - 448) / 2, (geo.designH - 420) / 2, 420, 420)
        callLiveVideoView = TextureView(context).apply {
            visibility = View.GONE
            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                    callLiveSurface?.release()
                    val surf = Surface(st)
                    callLiveSurface = surf
                    MuseRoomsRuntime.attachVideoSurface(surf)
                    if (lastLiveVideoW > 0 && lastLiveVideoH > 0) {
                        applyAspectFitMatrix(callLiveVideoView, lastLiveVideoW, lastLiveVideoH)
                    }
                }

                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
                    if (lastLiveVideoW > 0 && lastLiveVideoH > 0) {
                        applyAspectFitMatrix(callLiveVideoView, lastLiveVideoW, lastLiveVideoH)
                    }
                }

                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                    MuseRoomsRuntime.attachVideoSurface(null)
                    callLiveSurface?.release()
                    callLiveSurface = null
                    return true
                }

                override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
            }
        }
        val videoBackdrop = View(context).apply { setBackgroundColor(Color.WHITE) }
        callBodyFrame.addView(videoBackdrop, MATCH_PARENT, MATCH_PARENT)
        callBodyFrame.place(callLiveVideoView, 35, 35, 350, 350)
        callLiveVideoCover = View(context).apply { setBackgroundColor(Color.WHITE) }
        callBodyFrame.addView(callLiveVideoCover, MATCH_PARENT, MATCH_PARENT)
        callAvatarImage = ImageView(context).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setBackgroundColor(Color.WHITE)
        }
        callBodyFrame.place(callAvatarImage, 19, 38, 382, 382)
        stageVisualizer = StageVisualizerView(context).apply { background = orb }
        callBodyFrame.addView(stageVisualizer, MATCH_PARENT, MATCH_PARENT)
        // A quiet status line; the captions below are what matters.
        callHeaderText = label("", 17, true).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            setTextColor(mint)
            alpha = CALL_HEADER_ALPHA
            letterSpacing = 0.02f
        }
        place(callHeaderText, glassX + 26, glassY + glassH - 44, 330, 32)
        // The words fade to clear toward an edge only while there are more of them past it, over a
        // length that grows with how much is hidden, so a line is never cut by a hard edge.
        captionScrollView = object : ScrollView(context) {
            override fun getBottomFadingEdgeStrength() =
                ((captionBottom() - scrollY).toFloat() / CAPTION_FADE_PX).coerceIn(0f, 1f)
            override fun getTopFadingEdgeStrength() =
                ((scrollY - captionWordsTop()).toFloat() / CAPTION_FADE_PX).coerceIn(0f, 1f)

            // Drags and flings stop at the first line instead of running on into the blank space
            // above it. The follower uses scrollTo, so it still glides up through that space.
            override fun onOverScrolled(scrollX: Int, scrollY: Int, clampedX: Boolean, clampedY: Boolean) {
                val top = minOf(captionWordsTop(), captionBottom(), this.scrollY)
                super.onOverScrolled(scrollX, scrollY.coerceAtLeast(top), clampedX, clampedY)
            }
        }.apply {
            // No padding: the fades end at the view's own edges. In padding, words drew unfaded
            // and were cut at the edge.
            isVerticalScrollBarEnabled = false
            // Only a real drag counts as reading back; a tap leaves the captions following along.
            val slop = android.view.ViewConfiguration.get(context).scaledTouchSlop
            var downY = 0f
            setOnTouchListener { _, ev ->
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> downY = ev.y
                    MotionEvent.ACTION_MOVE -> if (kotlin.math.abs(ev.y - downY) > slop &&
                        captionBottom() > captionWordsTop() &&  // all of it already shows: nothing to read back
                        captionBottom() - scrollY > CAPTION_AT_LATEST_PX
                    ) {
                        userScrolledUp = true
                        showJumpLatest(true)
                        scheduleAutoScrollResume()
                    }
                }
                false
            }
            // Back at the newest words by hand: follow along again, as the button would.
            setOnScrollChangeListener { _, _, y, _, _ ->
                if (userScrolledUp && captionBottom() - y <= CAPTION_AT_LATEST_PX) {
                    lastAutoScrollResetJob?.cancel()
                    userScrolledUp = false
                    showJumpLatest(false)
                    glideToLatest()
                }
            }
            setOnClickListener { interruptIfSpeaking() }
            captionTextView = TextView(context).apply {
                setTextSize(TypedValue.COMPLEX_UNIT_PX, 26f)
                setLineSpacing(0f, 1.36f)
                letterSpacing = 0.01f
                setTextColor(0xFFFFFFFF.toInt())
                setShadowLayer(12f, 0f, 1f, 0x40000000)
                gravity = Gravity.START
            }
            // Words that came before the card was laid out: the follower had stopped at the old end.
            captionTextView.addOnLayoutChangeListener { _, _, top, _, bottom, _, oldTop, _, oldBottom ->
                if (bottom - top != oldBottom - oldTop && !userScrolledUp) glideToLatest()
            }
            addView(captionTextView, FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            isVerticalFadingEdgeEnabled = true
            setFadingEdgeLength(CAPTION_FADE_PX)
            // Like Siri: the newest words sit at the bottom and the conversation grows upward.
            // A blank space one card tall above the words lets even the first line sit at the
            // bottom by scrolling, so every new line moves up the same smooth way.
            addOnLayoutChangeListener { v, _, top, _, bottom, _, oldTop, _, oldBottom ->
                val h = bottom - top
                if (h != oldBottom - oldTop && captionTextView.paddingTop != h) {
                    captionTextView.setPadding(0, h, 0, CAPTION_REST_PX)
                    v.post { (v as ScrollView).scrollTo(0, captionBottom()) }
                }
            }
        }
        // The card's full height for words now that the hang-up button sits beside Muse.
        // From the card's top edge, so old lines fade out inside it; the bottom stays where it was.
        place(captionScrollView, glassX + 24, glassY, glassW - 48, 40 - glassY + glassH - 70)  // 24 units in from both sides; ends above the hang-up button
        jumpLatestBtn = TextView(context).apply {
            text = getString(R.string.call_jump_latest)
            // In the canvas's units like every label: it is scaled to the screen with it.
            setTextSize(TypedValue.COMPLEX_UNIT_PX, 17f)
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            maxLines = 1
            setPadding(14, 0, 14, 0)
            // The dark pill of the volume display, a step lighter than the card and nearly solid:
            // the words pass behind it.
            background = roundedBg(0xF2383C47.toInt(), 22f, 0x33FFFFFF, 1)
            visibility = View.GONE
            setOnClickListener {
                userScrolledUp = false
                showJumpLatest(false)
                captionScrollView.post { glideToLatest() }
            }
        }
        // Centered in the card, on the hang-up button's row.
        place(jumpLatestBtn, glassX + (glassW - 140) / 2, glassY + glassH - 46 - 22, 140, 44)
        // Hang up: a round red button with only the handset, as on a phone.
        hangupBtn = TextView(context).apply {
            // Clearly the way out without shouting: a clean coral red, slightly translucent.
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(0xD9F2555A.toInt())
            }
            contentDescription = getString(R.string.call_hangup)
            val handset = getDrawable(R.drawable.ic_hangup)!!.mutate().apply { setTint(Color.WHITE) }
            foreground = android.graphics.drawable.InsetDrawable(handset, 9)
            setOnClickListener { MuseRoomsRuntime.hangupCall() }
            visibility = View.GONE
        }
    }

    private lateinit var setupProgress: LinearLayout
    private val SETUP_DONE_COLUMN = 220
    private lateinit var setupAvatar: FrameLayout
    private lateinit var setupAvatarImage: ImageView
    private val setupPrefs by lazy { getSharedPreferences("setup", MODE_PRIVATE) }
    /** True while the setup shows only what an update added. */
    private var setupForUpdate = false
    private var setupUpdateChecked = false

    /** The setup version this device has been through; a device set up before versions were kept is 1. */
    private fun setupDone(): Int = setupPrefs.getInt("done", 1)

    private fun finishSetup() {
        setupPrefs.edit().putInt("done", SETUP_VERSION).apply()
        setupForUpdate = false
        MuseRoomsRuntime.openSetupStep(null)
    }

    /** Once per start, on standby: shows the setup screens an update added since this device was set up. */
    private fun offerNewSetup(st: MuseRoomsUiState) {
        if (setupUpdateChecked || !st.hasSdkToken || !st.isPaired || st.effectiveStage != ScreenStage.STANDBY) return
        setupUpdateChecked = true
        val done = setupDone()
        val first = SETUP_STEP_SINCE.indexOfFirst { it > done }
        if (first < 0) return
        setupForUpdate = true
        MuseRoomsRuntime.openSetupStep(first + 1)
    }

    /**
     * Setup in four screens: the SDK token, pairing with the Muse app, the passcode, and done. The
     * same ground and buttons as the settings; a bar at the top shows how far along it is.
     */
    private fun buildSetupLayout() = FrameLayout(this).apply {
        visibility = View.GONE
        setBackgroundColor(0xFF11172E.toInt())
        isClickable = true
        place(ImageView(context).apply {
            setImageBitmap(markBitmap(MUSE_BLUE, false))
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, geo.mark.x, geo.mark.y, geo.mark.w, geo.mark.h)
        setupProgress = LinearLayout(context).apply { gravity = Gravity.CENTER }
        repeat(SETUP_STEPS) { i ->
            setupProgress.addView(View(context), LinearLayout.LayoutParams(72, 6).apply { if (i > 0) marginStart = 10 })
        }
        place(setupProgress, (geo.designW - 300) / 2, 44, 300, 6)
        setupCloseBtn = roundButton(R.drawable.ic_close, getString(R.string.cd_back_to_standby)) {
            // Closing what an update added counts as seen: it is not offered again.
            if (setupForUpdate) finishSetup() else MuseRoomsRuntime.openSetupStep(null)
        }
        place(setupCloseBtn, geo.designW - 94, 24, 54, 54)
        fun text(size: Int, color: Int, bold: Boolean = false) = label("", size, bold).apply {
            gravity = Gravity.START or Gravity.TOP
            setTextColor(color)
            setLineSpacing(6f, 1f)
        }
        setupStepHeader = text(17, 0xFF8FA3CC.toInt(), bold = true)
        place(setupStepHeader, 48, 92, geo.designW - 96, 26)
        setupTitle = text(32, Color.WHITE, bold = true)
        place(setupTitle, 48, 120, geo.designW - 96, 46)
        setupStatus = text(20, 0xFFD4DAEF.toInt())
        place(setupStatus, 48, 174, geo.designW - 96, 64)
        setupHelpTitle = text(17, 0xFF8FA3CC.toInt(), bold = true)
        place(setupHelpTitle, 48, 246, geo.designW - 96, 26)
        setupHelp = text(18, 0xFFD4DAEF.toInt())
        place(setupHelp, 48, 274, geo.designW - 96, 100)
        val actions = LinearLayout(context).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL }
        setupSecondaryBtn = label("", 20, true).apply {
            background = roundedBg(0x12FFFFFF, 28f, 0x2BFFFFFF, 1)
            setPadding(28, 0, 28, 0)
        }
        actions.addView(setupSecondaryBtn, LinearLayout.LayoutParams(WRAP_CONTENT, 56).apply { marginEnd = 14 })
        setupPrimaryBtn = label("", 20, true).apply { setPadding(32, 0, 32, 0) }
        actions.addView(setupPrimaryBtn, WRAP_CONTENT, 56)
        place(actions, 48, geo.designH - 92, geo.designW - 96, 56)
        // The owner's Muse in a round frame on the done screen.
        setupAvatarImage = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) = outline.setOval(0, 0, view.width, view.height)
            }
            clipToOutline = true
        }
        setupAvatar = FrameLayout(context).apply {
            visibility = View.GONE
            background = android.graphics.drawable.GradientDrawable().apply {
                shape = android.graphics.drawable.GradientDrawable.OVAL
                setColor(0x12FFFFFF)
                setStroke(4, MUSE_BLUE)
            }
            setPadding(8, 8, 8, 8)
            addView(setupAvatarImage, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        }
        // Centred over the done button, which takes the column's width on that screen.
        place(setupAvatar, geo.designW - 48 - SETUP_DONE_COLUMN / 2 - 92, 124, 184, 184)
    }

    private fun buildSettingsOverlay() = FrameLayout(this).apply {
        val overlay = this
        setBackgroundColor(0xFF11172E.toInt())
        visibility = View.GONE
        isClickable = true
        place(label(getString(R.string.settings_title), 30, true).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
        }, 40, 24, 400, 54)
        // Through setSettingsShown, so the room (paused under the settings) plays again.
        place(roundButton(R.drawable.ic_close, getString(R.string.cd_close)) { setSettingsShown(false) }, geo.designW - 94, 24, 54, 54)
        // The groups down the left; the chosen group's rows on the right, scrolling under the title.
        val rail = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        place(rail, 24, 96, SETTINGS_RAIL_W, geo.designH - 96 - 16)
        val scroll = ScrollView(context).apply { isVerticalScrollBarEnabled = true }
        place(scroll, SETTINGS_PANE_X, 88, geo.designW - SETTINGS_PANE_X, geo.designH - 88)
        settingsScroll = scroll
        val pages = mutableListOf<LinearLayout>()
        val tabs = mutableListOf<LinearLayout>()
        fun select(index: Int) {
            tabs.forEachIndexed { i, tab ->
                val on = i == index
                tab.background = if (on) roundedBg(0x1FFFFFFF, 16f) else null
                tab.alpha = if (on) 1f else 0.62f
            }
            scroll.removeAllViews()
            scroll.addView(pages[index], FrameLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            scroll.scrollTo(0, 0)
        }
        settingsSelect = ::select
        var body = LinearLayout(context)
        /** Starts a group of rows, with its tab down the left; returns its place for [settingsSelect]. */
        fun section(title: String, icon: Int): Int {
            val index = pages.size
            body = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, 0, 40, 28)
            }
            pages += body
            val tab = LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(16, 0, 12, 0)
                addView(ImageView(context).apply { setImageResource(icon) }, LinearLayout.LayoutParams(26, 26))
                addView(label(title, 20, true).apply {
                    gravity = Gravity.START or Gravity.CENTER_VERTICAL
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }, LinearLayout.LayoutParams(0, MATCH_PARENT, 1f).apply { marginStart = 14 })
                setOnClickListener { lastInteractionMs = SystemClock.elapsedRealtime(); select(index) }
            }
            tabs += tab
            rail.addView(tab, LinearLayout.LayoutParams(MATCH_PARENT, SETTINGS_TAB_H).apply { if (index > 0) topMargin = 4 })
            return index
        }
        fun row(title: String): LinearLayout {
            val line = LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                // A hairline between rows of a group, none above the first.
                background = android.graphics.drawable.LayerDrawable(arrayOf(
                    android.graphics.drawable.ColorDrawable(0x1AFFFFFF))).apply { setLayerHeight(0, 1) }
            }
            line.addView(label(title, 22).apply { gravity = Gravity.CENTER_VERTICAL }, LinearLayout.LayoutParams(0, 72, 1f))
            body.addView(line, LinearLayout.LayoutParams(MATCH_PARENT, 72))
            return line
        }
        // A row's state under its name, in small grey type: the row grows to two lines.
        fun LinearLayout.status(): TextView {
            val title = getChildAt(0) as TextView
            removeViewAt(0)
            val texts = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
            texts.addView(title.apply { gravity = Gravity.START }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            val state = label("", 16).apply {
                gravity = Gravity.START
                setTextColor(0xFFB4C1DF.toInt())
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
            }
            texts.addView(state, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = 2 })
            addView(texts, 0, LinearLayout.LayoutParams(0, 88, 1f))
            layoutParams = (layoutParams as LinearLayout.LayoutParams).apply { height = 88 }
            return state
        }
        fun LinearLayout.option(name: String, action: () -> Unit): TextView {
            val button = label(name, 19, true).apply {
                setPadding(24, 0, 24, 0)
                background = roundedBg(0x12FFFFFF, 24f, 0x2BFFFFFF, 1)
                setOnClickListener { action() }
            }
            addView(button, LinearLayout.LayoutParams(WRAP_CONTENT, 48).apply { marginStart = 12 })
            return button
        }
        fun LinearLayout.choice(names: List<String>, pick: (Int) -> Unit) = SegmentedChoice(this@MainActivity, names, pick).also {
            addView(it, LinearLayout.LayoutParams(WRAP_CONTENT, SegmentedChoice.HEIGHT).apply { marginStart = 12 })
        }

        section(getString(R.string.settings_section_talk), R.drawable.ic_mic)
        // Only once a word was learned from the owner's voice.
        val wordRow = row(getString(R.string.settings_row_wake_word))
        val word = wordRow.option("") { showWakeWordPicker() }.apply {
            maxWidth = 520
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val sensitivity = row(getString(R.string.settings_row_sensitivity, WakeWords.HEY_MUSE))
        renderWakeWord = { words ->
            // The owner's own word is private: the sample screens show the usual one.
            val phrase = if (MuseRoomsRuntime.state.value.previewTime != null) WakeWords.HEY_MUSE else words.phrase
            wordRow.visibility = if (words.own == null) View.GONE else View.VISIBLE
            word.text = dropdown(getString(R.string.settings_wake_quoted, phrase))
            (sensitivity.getChildAt(0) as TextView).text = getString(R.string.settings_row_sensitivity, phrase)
        }
        renderWakeWord(WakeWords.state.value)
        sensitivityChoice = sensitivity.choice(listOf(R.string.settings_sensitivity_low, R.string.settings_sensitivity_default, R.string.settings_sensitivity_high).map(::getString)) {
            MuseRoomsRuntime.setWakeSensitivity(SENSITIVITIES[it])
        }
        val modes = row(getString(R.string.settings_row_call_mode))
        modeChoice = modes.choice(listOf(R.string.settings_mode_voice, R.string.settings_mode_video).map(::getString)) {
            if (MuseRoomsRuntime.state.value.videoCallEnabled != (it == 1)) MuseRoomsRuntime.toggleVideoCallMode()
        }
        // How long a call waits through silence before it hangs up.
        val silence = row(getString(R.string.settings_row_silence))
        silenceChoice = silence.choice(listOf(R.string.settings_silence_short, R.string.settings_silence_standard, R.string.settings_silence_long).map(::getString)) {
            MuseRoomsRuntime.setSilenceLength(it)
        }
        chatButton = row(getString(R.string.settings_row_chat)).option("") { showChatPicker() }.apply {
            maxWidth = 520
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        section(getString(R.string.settings_section_quick), R.drawable.ic_bolt)
        quickSwitch = museSwitch(getString(R.string.settings_row_quick)) { QuickActions.setEnabled(it) }
        quickSwitch.isChecked = QuickActions.enabled.value
        // Two lines: the name, and in a few words what it does.
        row(getString(R.string.settings_row_quick)).apply {
            (getChildAt(0) as TextView).apply {
                text = android.text.SpannableStringBuilder(getString(R.string.settings_row_quick)).apply {
                    append("\n")
                    val start = length
                    append(getString(R.string.settings_row_quick_hint))
                    setSpan(android.text.style.AbsoluteSizeSpan(16), start, length, 0)
                    setSpan(android.text.style.ForegroundColorSpan(0x99FFFFFF.toInt()), start, length, 0)
                }
                setLineSpacing(4f, 1f)
            }
            layoutParams = (layoutParams as LinearLayout.LayoutParams).apply { height = 88 }
            (getChildAt(0).layoutParams as LinearLayout.LayoutParams).height = 88
            addView(quickSwitch, 90, 60)
        }
        row(getString(R.string.settings_row_quick_list)).option(getString(R.string.settings_action_show)) { showQuickActions() }

        section(getString(R.string.settings_section_phone), R.drawable.ic_smartphone)
        phoneButton = row(getString(R.string.settings_row_phone)).option("") { showPhonePicker(turnOn = false) }.apply {
            maxWidth = 520
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        // The Echo Show asks the set device to connect while it is away (a system install only).
        phoneAutoSwitch = museSwitch(getString(R.string.settings_row_phone_auto)) { on ->
            when {
                on && !MuseRoomsRuntime.canReachPhone() -> {
                    phoneAutoSwitch.isChecked = false
                    showCommandResult(getString(R.string.settings_phone_auto_unavailable))
                }
                on && MuseRoomsRuntime.phoneAddress() == null -> {
                    phoneAutoSwitch.isChecked = false
                    showPhonePicker(turnOn = false)
                }
                else -> MuseRoomsRuntime.setPhoneAutoConnect(on)
            }
        }
        row(getString(R.string.settings_row_phone_auto)).addView(phoneAutoSwitch, 90, 60)
        // Talk only while the device the owner set is connected over Bluetooth.
        phoneRequiredSwitch = museSwitch(getString(R.string.settings_row_phone_required)) { on ->
            // Turning it on with no device set asks for one; cancelling leaves it off.
            if (on && MuseRoomsRuntime.phoneAddress() == null) {
                phoneRequiredSwitch.isChecked = false
                showPhonePicker(turnOn = true)
            } else {
                MuseRoomsRuntime.setPhoneRequired(on)
            }
        }
        row(getString(R.string.settings_row_phone_required)).addView(phoneRequiredSwitch, 90, 60)
        // Only an Echo Show set up to take the phone's calls can record them.
        recordCallsSwitch = museSwitch(getString(R.string.settings_row_record_calls)) { on ->
            if (on) {
                recordCallsSwitch.isChecked = false
                askRecordCalls()
            } else MuseRoomsRuntime.setRecordCalls(false)
        }
        if (MuseRoomsRuntime.echoPhone != null) row(getString(R.string.settings_row_record_calls)).addView(recordCallsSwitch, 90, 60)
        // Which of the iPhone's apps may show their notifications here.
        row(getString(R.string.settings_row_phone_notices)).option(getString(R.string.settings_action_change)) { showPhoneNotices() }
        // Kept on this device; Muse gets it only with the owner's yes.
        sensorLogSwitch = museSwitch(getString(R.string.settings_row_sensor_log)) { Sensors.setLogging(it) }
        row(getString(R.string.settings_row_sensor_log)).addView(sensorLogSwitch, 90, 60)
        // What of the iPhone Muse may see: its notifications, calls and contacts.
        row(getString(R.string.settings_row_muse_access)).option(getString(R.string.settings_action_change)) { showMuseAccess() }

        section(getString(R.string.settings_section_screen), R.drawable.ic_screen)
        row(getString(R.string.settings_row_widget_hosts)).option(getString(R.string.settings_action_change)) { showWidgetHosts() }
        // Off or a number of idle minutes before Muse goes to sleep.
        val sleep = row(getString(R.string.settings_row_auto_dim))
        autoDimChoice = sleep.choice(listOf(getString(R.string.settings_auto_sleep_off)) + AUTO_DIM_CHOICES.map { getString(R.string.settings_minutes, it) }) { index ->
            displayPrefs.edit().apply {
                putBoolean(PREF_AUTO_DIM_ENABLED, index > 0)
                if (index > 0) putInt(PREF_AUTO_DIM_MINUTES, AUTO_DIM_CHOICES[index - 1])
            }.apply()
            lastInteractionMs = SystemClock.elapsedRealtime()
            renderSettings(MuseRoomsRuntime.state.value)
        }
        // Full size, or half size that the device scales up (much less of Muse's video allowance).
        val sceneSize = row(getString(R.string.settings_row_scene_size))
        sceneSizeChoice = sceneSize.choice(listOf(R.string.settings_scene_full, R.string.settings_scene_half).map(::getString)) {
            io.github.muserooms.service.SceneSize.set(this@MainActivity, it == 1)
            renderSettings(MuseRoomsRuntime.state.value)
        }

        fun clockSwitch(title: Int, key: String, checked: Boolean) {
            val name = getString(title)
            val toggle = museSwitch(name) { saveClock(key, it) }
            toggle.isChecked = checked
            row(name).addView(toggle, 90, 60)
        }
        clockSwitch(R.string.settings_row_clock, PREF_CLOCK, clock.enabled)
        clockSwitch(R.string.settings_row_seconds, PREF_SECONDS, clock.seconds)
        val sizes = listOf(R.string.settings_clock_standard, R.string.settings_clock_large).map(::getString)
        clockSizeChoice = row(getString(R.string.settings_row_clock_size)).choice(sizes) {
            saveClock(PREF_LARGE, it == 1)
        }
        clockSizeChoice.choose(if (clock.large) 1 else 0)

        section(getString(R.string.settings_section_muse), R.drawable.ic_bluetooth)
        val pairing = row(getString(R.string.settings_row_pairing))
        pairStatus = pairing.status()
        pairing.option(getString(R.string.settings_action_repair)) {
            setSettingsShown(false)
            MuseRoomsRuntime.openSetupStep(2)
        }
        val token = row(getString(R.string.settings_row_token))
        tokenStatus = token.status()
        token.option(getString(R.string.settings_action_change)) {
            setSettingsShown(false)
            showTokenInputDialog()
        }
        settingsDevicePage = section(getString(R.string.settings_section_device), R.drawable.ic_gear)
        val pinRow = row(getString(R.string.settings_row_pin))
        pinStatus = pinRow.status()
        pinButton = pinRow.option(getString(R.string.settings_action_change)) { setNewPin() }
        pinClearButton = pinRow.option(getString(R.string.settings_action_pin_clear)) {
            ownerPin.clear()
            renderSettings(MuseRoomsRuntime.state.value)
        }
        // The version it is on or a newer one, then Check and Update.
        val update = row(getString(R.string.settings_row_update))
        updateRow = update
        updateStatus = update.status()
        checkButton = update.option(getString(R.string.settings_action_check)) { onCheckButton() }
        updateButton = update.option(getString(R.string.settings_action_update)) { onUpdateButton() }
        row(getString(R.string.settings_row_whats_new)).option(getString(R.string.settings_action_show)) { showWhatsNew() }
        // Off or daily, and apart from it the hour a newer version installs by itself.
        val auto = row(getString(R.string.settings_row_auto_update))
        autoRepeatButton = auto.option("") { showAutoRepeatPicker() }
        autoUpdateButton = auto.option("") { showAutoUpdatePicker() }
        row(getString(R.string.settings_action_system_settings)).option(getString(R.string.settings_action_open)) {
            setSettingsShown(false)
            io.github.muserooms.kiosk.Kiosk.openSystemSettings(this@MainActivity)
        }
        select(0)
    }

    private var hostsDialog: android.app.Dialog? = null

    /**
     * Service workers' requests skip the WebViews' request hooks. A widget or room page could
     * register one to reach any host, so their scripts are refused for the made-up local hosts.
     * muse.ai's own workers are left alone.
     */
    private fun blockLocalServiceWorkers() = runCatching {
        android.webkit.ServiceWorkerController.getInstance().setServiceWorkerClient(object : android.webkit.ServiceWorkerClient() {
            override fun shouldInterceptRequest(request: android.webkit.WebResourceRequest): android.webkit.WebResourceResponse? {
                val host = request.url.host.orEmpty()
                val local = host == WIDGET_DOMAIN || host.endsWith(".$WIDGET_DOMAIN") || host == "room.local"
                return if (local) blockedResponse() else null
            }
        })
    }

    private val ownerPin by lazy { io.github.muserooms.service.OwnerPin.of(this) }
    /** True while the settings the owner opened are on screen. */
    private var ownerUnlocked = false
    private lateinit var pinStatus: TextView
    private lateinit var pinButton: TextView
    private lateinit var pinClearButton: TextView

    /**
     * Runs [action] when the person at the screen is taken to be the owner: the settings are open
     * already, the device set for the phone switch is connected, or the PIN is entered. With no PIN
     * set it runs at once (the settings then ask for one). Returns true when [action] ran now.
     */
    private fun withOwner(question: Any? = null, onCancel: () -> Unit = {}, action: () -> Unit): Boolean {
        val st = MuseRoomsRuntime.state.value
        if (ownerUnlocked || (st.phoneName.isNotEmpty() && st.phoneConnected) || !ownerPin.isSet) {
            action()
            return true
        }
        showPinPad(getString(R.string.dialog_pin_title), getString(R.string.dialog_pin_lead), question, onCancel) { pin ->
            when (val res = ownerPin.check(pin)) {
                io.github.muserooms.service.OwnerPin.Result.Ok -> { action(); null }
                io.github.muserooms.service.OwnerPin.Result.Wrong -> getString(R.string.dialog_pin_wrong)
                is io.github.muserooms.service.OwnerPin.Result.Wait -> {
                    val seconds = ((res.ms + 999) / 1000).toInt()
                    resources.getQuantityString(R.plurals.dialog_pin_wait, seconds, seconds)
                }
            }
        }
        return false
    }

    /** Asks for a new PIN twice and saves it. */
    private fun setNewPin(onSet: () -> Unit = {}) {
        showPinPad(getString(R.string.dialog_pin_new_title), getString(R.string.dialog_pin_new_lead)) { first ->
            if (!io.github.muserooms.service.OwnerPin.isValid(first)) return@showPinPad getString(R.string.dialog_pin_length)
            showPinPad(getString(R.string.dialog_pin_new_title), getString(R.string.dialog_pin_again_lead)) { second ->
                if (second != first) return@showPinPad getString(R.string.dialog_pin_mismatch)
                ownerPin.set(first)
                if (settingsOverlay.visibility == View.VISIBLE) renderSettings(MuseRoomsRuntime.state.value)
                onSet()
                null
            }
            null
        }
    }

    private var pinOverlay: View? = null
    /** The question the pad's PIN answers, if it is for one. */
    private var pinQuestion: Any? = null
    /** The pad goes without a PIN. */
    private var pinCancel: () -> Unit = {}

    private fun closePinPad(view: View? = pinOverlay, entered: Boolean = false) {
        view ?: return
        rootFrame.removeView(view)
        if (pinOverlay === view) {
            pinOverlay = null
            pinQuestion = null
            val cancel = pinCancel
            pinCancel = {}
            if (!entered) cancel()
        }
        // A widget's hosts may still wait for an answer (the pad was cancelled): ask again shortly.
        uiScope.launch { kotlinx.coroutines.delay(800); if (pinOverlay == null) askWidgetHosts() }
    }

    /** A question went, answered or not: a PIN for it would answer nothing. [now]: the one that shows, or null. */
    private inline fun <reified T : Any> dropPinPad(now: T?) {
        if (pinQuestion is T && pinQuestion !== now) closePinPad()
    }

    /**
     * A full-screen PIN pad: the text on the left, large keys on the right. [onPin] gets each PIN
     * entered and returns null to close the pad, or a message to show before the next try.
     */
    private fun showPinPad(title: String, lead: String, question: Any? = null, onCancel: () -> Unit = {}, onPin: (String) -> String?) {
        closePinPad()
        val k = geo.scale
        fun s(v: Int) = (v * k).toInt()
        val pin = StringBuilder()
        val overlay = FrameLayout(this).apply {
            // The same ground as the settings, so it reads as part of them.
            setBackgroundColor(0xFF11172E.toInt())
            isClickable = true   // nothing behind it takes a tap
        }
        val columns = LinearLayout(this).apply {
            gravity = Gravity.CENTER_VERTICAL
            setPadding(s(72), s(24), s(104), s(24))
        }
        val left = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun leftText(value: String, size: Int, color: Int, bold: Boolean = false, top: Int = 0) =
            label(value, s(size), bold).apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setTextColor(color)
                setLineSpacing(0f, 1.25f)
            }.also { left.addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = s(top) }) }
        leftText(title, 30, Color.WHITE, bold = true)
        leftText(lead, 20, 0xD9FFFFFF.toInt(), top = 14)
        val dots = leftText("", 26, Color.WHITE, bold = true, top = 30).apply { letterSpacing = 0.35f }
        val message = leftText("", 19, 0xFFFFB4A8.toInt(), top = 12)
        fun showDots() { dots.text = if (pin.isEmpty()) "–" else "●".repeat(pin.length) }
        showDots()
        val keys = android.widget.GridLayout(this).apply { columnCount = 3 }
        // Round keys, like a phone's keypad, drawn like the settings' buttons; OK in Muse blue.
        fun key(text: String, filled: Boolean = false, onTap: () -> Unit) {
            keys.addView(label(text, s(if (filled) 24 else 30), true).apply {
                background = android.graphics.drawable.GradientDrawable().apply {
                    shape = android.graphics.drawable.GradientDrawable.OVAL
                    if (filled) setColor(MUSE_BLUE) else {
                        setColor(0x12FFFFFF)
                        setStroke(maxOf(1, s(1)), 0x2BFFFFFF)
                    }
                }
                setOnClickListener { lastInteractionMs = SystemClock.elapsedRealtime(); onTap() }
            }, android.widget.GridLayout.LayoutParams().apply {
                width = s(84); height = s(84)
                setMargins(s(14), s(8), s(14), s(8))
            })
        }
        fun digit(d: Char) {
            if (pin.length < 8) pin.append(d)
            message.text = ""
            showDots()
        }
        ('1'..'9').forEach { d -> key(d.toString()) { digit(d) } }
        key("⌫") { if (pin.isNotEmpty()) pin.setLength(pin.length - 1); showDots() }
        key("0") { digit('0') }
        key("OK", filled = true) {
            val entered = pin.toString()
            pin.setLength(0)
            showDots()
            val answer = onPin(entered)
            if (answer == null) closePinPad(overlay, entered = true) else message.text = answer
        }
        columns.addView(left, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginEnd = s(32) })
        columns.addView(keys)
        overlay.addView(columns, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        // The Muse mark where it sits on every screen.
        overlay.addView(ImageView(this).apply {
            setImageBitmap(markBitmap(MUSE_BLUE, false))
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, FrameLayout.LayoutParams(s(geo.mark.w), s(geo.mark.h)).apply { setMargins(s(geo.mark.x), s(geo.mark.y), 0, 0) })
        overlay.addView(
            roundButton(R.drawable.ic_close, getString(R.string.dialog_cancel)) { closePinPad(overlay) },
            FrameLayout.LayoutParams(s(54), s(54), Gravity.TOP or Gravity.END).apply { setMargins(0, s(20), s(20), 0) },
        )
        rootFrame.addView(overlay, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        pinOverlay = overlay
        pinQuestion = question
        pinCancel = onCancel
    }

    /** A dialog drawn as a card in the screen's own style: a dark translucent panel with rounded corners. */
    private val shownCards = mutableSetOf<android.app.Dialog>()

    private inner class MuseCard(width: Int) {
        val k = geo.scale
        fun s(v: Int) = (v * k).toInt()
        val dialog = android.app.Dialog(this@MainActivity)
        val body = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(s(36), s(30), s(36), s(28))
            background = roundedBg(0xF2141C30.toInt(), 28f * k, 0x33FFFFFF, maxOf(1, s(1)))
        }
        private val w = s(width)

        fun text(value: CharSequence, size: Int, color: Int = Color.WHITE, bold: Boolean = false, top: Int = 0): TextView =
            label(value, s(size), bold).apply {
                gravity = Gravity.START or Gravity.CENTER_VERTICAL
                setTextColor(color)
                setLineSpacing(0f, 1.25f)
            }.also { body.addView(it, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = s(top) }) }

        fun chip(value: String): TextView = label(value, s(20), true).apply {
            setPadding(s(18), s(10), s(18), s(10))
            background = roundedBg(0x1FFFFFFF, 18f * k)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.MIDDLE
        }

        fun button(text: String, filled: Boolean, action: () -> Unit): TextView = label(text, s(20), true).apply {
            setPadding(s(30), 0, s(30), 0)
            minWidth = s(130)
            background = if (filled) roundedBg(mint, 26f * k) else roundedBg(0, 26f * k, 0x66FFFFFF, maxOf(1, s(2)))
            setTextColor(if (filled) 0xFF141C30.toInt() else Color.WHITE)
            setOnClickListener { lastInteractionMs = SystemClock.elapsedRealtime(); action() }
        }

        /** The buttons, right-aligned along the bottom; [centre] (a hint such as a chevron) sits mid-row, [note] in grey at the start. */
        fun buttons(vararg views: TextView, centre: View? = null, note: String? = null, top: Int = 24) {
            val row = LinearLayout(this@MainActivity).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL }
            views.forEachIndexed { i, v ->
                row.addView(v, LinearLayout.LayoutParams(WRAP_CONTENT, s(52)).apply { if (i > 0) marginStart = s(14) })
            }
            val holder = FrameLayout(this@MainActivity)
            holder.addView(row, FrameLayout.LayoutParams(MATCH_PARENT, s(52)))
            centre?.let { holder.addView(it, FrameLayout.LayoutParams(s(34), s(34), Gravity.CENTER)) }
            note?.let {
                holder.addView(label(it, s(16)).apply { setTextColor(0x99FFFFFF.toInt()) },
                    FrameLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT, Gravity.START or Gravity.CENTER_VERTICAL))
            }
            body.addView(holder, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = s(top) })
        }

        fun show(cancelable: Boolean): android.app.Dialog = dialog.apply {
            requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
            setContentView(body)
            setCancelable(cancelable)
            window?.apply {
                setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
                setLayout(w, WRAP_CONTENT)
                setDimAmount(0.55f)
            }
            shownCards.removeAll { !it.isShowing }
            shownCards += this@apply
            show()
        }
    }

    private var museReadsDialog: android.app.Dialog? = null

    /**
     * Muse wants to read the iPhone's notices, calls or contacts: the owner says yes this time, yes for good, or no,
     * here or by voice ([OwnerAsk.answerByVoice]). The card goes when the question does.
     */
    private fun askMuseReads(question: MuseReadGate.Question?) {
        dropPinPad(question)
        // The card of an earlier question would answer that one.
        museReadsDialog?.dismiss()
        museReadsDialog = null
        if (question == null) return
        lateinit var dialog: android.app.Dialog
        val (title, lead) = when (question.what) {
            MuseReads.NOTICES -> getString(R.string.dialog_muse_reads_title) to getString(R.string.dialog_muse_reads_lead)
            MuseReads.CALLS -> getString(R.string.dialog_muse_calls_title) to getString(R.string.dialog_muse_calls_lead)
            MuseReads.CONTACTS -> getString(R.string.dialog_muse_contacts_title) to getString(R.string.dialog_muse_contacts_lead, question.detail)
            MuseReads.NEARBY -> getString(R.string.dialog_muse_nearby_title) to
                getText(if (question.detail == Sensors.LOG) R.string.dialog_muse_nearby_lead_log else R.string.dialog_muse_nearby_lead)
            MuseReads.LIGHT -> getString(R.string.dialog_muse_light_title) to
                getText(if (question.detail == Sensors.LOG) R.string.dialog_muse_light_lead_log else R.string.dialog_muse_light_lead)
            MuseReads.RECORDINGS -> getString(R.string.dialog_muse_recording_title) to getString(R.string.dialog_muse_recording_lead, question.detail)
        }
        dialog = ownerQuestion(title, lead,
            onDismiss = { if (museReadsDialog === dialog) museReadsDialog = null; askWidgetHosts() },
            question = question, onPinCancel = { MuseReadGate.answer(question, OwnerAsk.Answer.DENY) }) { MuseReadGate.answer(question, it) }
        museReadsDialog = dialog
    }

    /** Muse is asked to call someone: the call card asks the owner, who answers there or by voice. */
    private fun askCallOut(card: CallOut.Card?) {
        dropPinPad(card)
        OwnerAsk.callTarget = null
        if (card != null && !card.placing) {
            if (MuseRoomsRuntime.state.value.resting) MuseRoomsRuntime.setResting(false)
            lastInteractionMs = SystemClock.elapsedRealtime()
            // The card is under a web page.
            if (musePanel.isOpen) SpaceControls.close()
            // A yes said aloud needs an owner no PIN is needed for.
            OwnerAsk.callTarget = { yes -> if (!yes || ownerTrusted()) CallOut.answer(card, yes) }
        }
        renderState(MuseRoomsRuntime.state.value)
        if (card == null) askWidgetHosts()
    }

    private fun numberAndKind(c: Callee): String {
        val kind = when (c.kind) {
            "mobile" -> R.string.number_mobile
            "home" -> R.string.number_home
            "work" -> R.string.number_work
            else -> return c.number
        }
        return getString(R.string.number_with_kind, c.number, getString(kind))
    }

    /** Whether "yes" needs no PIN now: as [withOwner] lets it through without the pad. */
    private fun ownerTrusted(): Boolean {
        val st = MuseRoomsRuntime.state.value
        return ownerUnlocked || (st.phoneName.isNotEmpty() && st.phoneConnected) || !ownerPin.isSet
    }

    /**
     * A question for the owner with three answers: no, yes this time, yes from now on. Words said
     * in a conversation answer it too ([OwnerAsk]). A yes on the screen goes through [withOwner];
     * a yes said aloud counts only when no PIN is needed then, as anyone in the room can speak.
     */
    private fun ownerQuestion(
        title: String, lead: CharSequence, extra: ((MuseCard) -> View)? = null, onDismiss: () -> Unit = {},
        question: Any? = null, onPinCancel: () -> Unit = {}, onAnswer: (OwnerAsk.Answer) -> Unit,
    ): android.app.Dialog {
        if (MuseRoomsRuntime.state.value.resting) MuseRoomsRuntime.setResting(false)
        lastInteractionMs = SystemClock.elapsedRealtime()
        val card = MuseCard(680)
        var answered = false
        val voice: (OwnerAsk.Answer) -> Unit = { a ->
            if (!answered && (a == OwnerAsk.Answer.DENY || ownerTrusted())) {
                answered = true
                card.dialog.dismiss()
                onAnswer(a)
            }
        }
        fun tap(a: OwnerAsk.Answer) {
            if (answered) return
            answered = true
            // The PIN pad covers the screen, so this card closes first.
            card.dialog.dismiss()
            if (a == OwnerAsk.Answer.DENY) onAnswer(a) else withOwner(question, onPinCancel) { onAnswer(a) }
        }
        card.text(title, 26, bold = true)
        card.text(lead, 19, 0xD9FFFFFF.toInt(), top = 14)
        extra?.let { card.body.addView(it(card), LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = card.s(8) }) }
        card.text(getText(R.string.dialog_owner_ask_voice), 17, 0x99FFFFFF.toInt(), top = 18)
        card.buttons(
            card.button(getString(R.string.dialog_owner_ask_deny), false) { tap(OwnerAsk.Answer.DENY) },
            card.button(getString(R.string.dialog_owner_ask_once), false) { tap(OwnerAsk.Answer.ONCE) },
            card.button(getString(R.string.dialog_owner_ask_always), true) { tap(OwnerAsk.Answer.ALWAYS) },
        )
        OwnerAsk.voiceTarget = voice
        card.dialog.setOnDismissListener { if (OwnerAsk.voiceTarget === voice) OwnerAsk.voiceTarget = null; onDismiss() }
        return card.show(cancelable = false)
    }

    /**
     * Asks the owner about hosts a widget wants to reach, one widget at a time, outside calls.
     * The answer holds for that widget only.
     */
    private fun askWidgetHosts() {
        if (MuseRoomsRuntime.state.value.callFace != null) return
        if (hostsDialog?.isShowing == true || museReadsDialog?.isShowing == true || CallOut.card.value != null || chatDialog?.isShowing == true || pinOverlay != null) return
        val w = WidgetControls.widgets.value.firstOrNull { it.hosts.pending.isNotEmpty() } ?: return
        val hosts = w.hosts.pending
        lateinit var dialog: android.app.Dialog
        dialog = ownerQuestion(
            getString(R.string.dialog_widget_hosts_title), getString(R.string.dialog_widget_hosts_lead, w.name),
            extra = { card ->
                LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    hosts.forEach { h -> addView(card.chip(h), LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = card.s(10) }) }
                    addView(label(getText(R.string.dialog_widget_hosts_note), card.s(17)).apply {
                        gravity = Gravity.START; setTextColor(0x99FFFFFF.toInt())
                    }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = card.s(18) })
                }
            },
            onDismiss = { if (hostsDialog === dialog) hostsDialog = null },
        ) { a ->
            uiScope.launch(Dispatchers.IO) {
                WidgetControls.decideHosts(w.name, hosts, a != OwnerAsk.Answer.DENY, once = a == OwnerAsk.Answer.ONCE)
            }
        }
        hostsDialog = dialog
    }

    /**
     * The phrases that work after "Hey Muse": the ones Muse registered (with a button to remove
     * each), then the built-in ones (music, each widget by what the owner calls it), each with a switch.
     */
    private fun showQuickActions() {
        val card = MuseCard(680)
        // As much of the card as possible goes to the list: a tighter frame and header.
        card.body.setPadding(card.s(36), card.s(22), card.s(36), card.s(20))
        card.text(getString(R.string.dialog_quick_title), 24, bold = true)
        card.text(getString(R.string.dialog_quick_lead), 16, 0x99FFFFFF.toInt(), top = 4)
        val cl = CardList(card)
        val list = cl.list
        fun heading(text: String) = cl.heading(text)
        fun entry(title: String, detail: String, trailing: View, trailingW: Int) = cl.entry(title, detail, trailing, trailingW)
        fun builtIn(key: String, title: String, detail: String) {
            val sw = museSwitch(title) { on -> QuickActions.setBuiltIn(key, on) }
            sw.isChecked = key !in QuickActions.off.value
            entry(title, detail, sw, card.s(90))
        }

        heading(getString(R.string.dialog_quick_music))
        val music = listOf(
            R.string.quick_say_next to R.string.quick_also_next, R.string.quick_say_previous to R.string.quick_also_previous,
            R.string.quick_say_play to R.string.quick_also_play, R.string.quick_say_pause to R.string.quick_also_pause,
            R.string.quick_say_restart to R.string.quick_also_restart, R.string.quick_say_queue to R.string.quick_also_queue,
        )
        QuickActions.musicKeys.zip(music).forEach { (key, texts) -> builtIn(key, getString(texts.first), getString(texts.second)) }

        heading(getString(R.string.dialog_quick_device))
        builtIn(QuickActions.VOLUME_KEY, getString(R.string.quick_say_volume), getString(R.string.quick_also_volume))
        builtIn(QuickActions.BRIGHTNESS_KEY, getString(R.string.quick_say_brightness), getString(R.string.quick_also_brightness))

        heading(getString(R.string.dialog_quick_widgets))
        WidgetControls.widgets.value.sortedBy { it.stamp }.forEach { w ->
            val word = QuickActions.spokenName(QuickActions.WidgetRef(w.name, w.words), resources.configuration.locales[0])
            builtIn(QuickActions.widgetKey(w.name), getString(R.string.quick_say_widget, word ?: w.name),
                getString(R.string.quick_widget_detail, w.name))
        }
        builtIn(QuickActions.widgetKey(WidgetControls.PLAYER), getString(R.string.quick_say_widget, getString(R.string.quick_player)),
            getString(R.string.quick_widget_detail, getString(R.string.quick_player)))
        builtIn(QuickActions.WIDGET_ANY, getString(R.string.quick_say_widget_any), getString(R.string.quick_widget_any_detail))
        builtIn(QuickActions.WIDGET_HIDE, getString(R.string.quick_say_widget_hide), getString(R.string.quick_widget_hide_detail))

        heading(getString(R.string.dialog_quick_registered))
        val actions = QuickActions.actions.value
        if (actions.isEmpty()) cl.note(getString(R.string.dialog_quick_none))
        actions.forEach { a ->
            val remove = cl.pill(getString(R.string.action_remove)).apply {
                // Laid out again from the start, so the card fits what is left.
                setOnClickListener { QuickActions.remove(a.phrase); card.dialog.dismiss(); showQuickActions() }
            }
            entry(a.phrase, android.icu.text.ListFormatter.getInstance(resources.configuration.locales[0]).format(a.steps.map { quickStepName(it) }), remove, card.s(90))
        }

        val chevron = ImageView(this).apply { setImageResource(R.drawable.ic_chevron_down) }
        card.body.addView(scrollWithHints(list, card, chevron), LinearLayout.LayoutParams(MATCH_PARENT, card.s(282)).apply { topMargin = card.s(4) })
        card.buttons(card.button(getString(R.string.cd_close), true) { card.dialog.dismiss() }, centre = chevron, top = 10)
        card.show(cancelable = true)
    }

    /**
     * A list for a [MuseCard] that scrolls ([scrollWithHints]): headed groups of rows with a title, an
     * optional detail line under it, something at the end (a switch or a [pill]) and optionally
     * something at the start (an app's icon).
     */
    private inner class CardList(private val card: MuseCard) {
        val list = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL }
        private val rowH = card.s(62)

        fun heading(text: String) = list.addView(label(text, card.s(15), true).apply {
            gravity = Gravity.START or Gravity.BOTTOM
            setTextColor(0xFF8FA3CC.toInt())
            letterSpacing = 0.06f
            setPadding(0, 0, 0, card.s(4))
        }, LinearLayout.LayoutParams(MATCH_PARENT, card.s(if (list.childCount == 0) 30 else 46)))

        /** A line or two of explanation, in grey. */
        fun note(text: String) = list.addView(label(text, card.s(15)).apply {
            gravity = Gravity.START
            setTextColor(0x99FFFFFF.toInt())
            setLineSpacing(0f, 1.2f)
            setPadding(0, 0, 0, card.s(8))
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        /** A small outlined button for the end of a row. */
        fun pill(text: String): TextView = label(text, card.s(17), true).apply {
            background = roundedBg(0x12FFFFFF, card.s(22).toFloat(), 0x2BFFFFFF, 1)
        }

        /** One point of a list, over as many lines as it needs. */
        fun point(text: String) = list.addView(LinearLayout(this@MainActivity).apply {
            fun part(s: String) = label(s, card.s(18)).apply {
                gravity = Gravity.START
                setTextColor(0xE6FFFFFF.toInt())
                setLineSpacing(0f, 1.2f)
            }
            addView(part("•"), LinearLayout.LayoutParams(card.s(20), WRAP_CONTENT))
            addView(part(text), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            setPadding(0, 0, 0, card.s(8))
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        /** A row; returns its detail line, to change later, or null without one. */
        fun entry(title: String, detail: String, trailing: View, trailingW: Int, leading: View? = null): TextView? {
            val row = LinearLayout(this@MainActivity).apply { gravity = Gravity.CENTER_VERTICAL }
            leading?.let {
                row.addView(it, LinearLayout.LayoutParams(card.s(36), card.s(36)).apply { marginEnd = card.s(14) })
            }
            val texts = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL }
            texts.addView(label(title, card.s(20), true).apply {
                gravity = Gravity.START; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
            })
            val sub = if (detail.isEmpty()) null else label(detail, card.s(15)).apply {
                gravity = Gravity.START; maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                setTextColor(0x99FFFFFF.toInt())
            }.also { texts.addView(it, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)) }
            row.addView(texts, LinearLayout.LayoutParams(0, rowH, 1f))
            row.addView(trailing, LinearLayout.LayoutParams(trailingW, card.s(if (trailing is android.widget.Switch) 56 else 44)))
            list.addView(row)
            return sub
        }
    }

    /**
     * [content] in a scroll box that shows when there is more: the text melts into the card's
     * colour at the bottom with a small chevron, and at the top once scrolled. No scroll bar.
     */
    private fun scrollWithHints(content: View, card: MuseCard, chevron: ImageView): View {
        val frame = FrameLayout(this)
        val scroll = android.widget.ScrollView(this).apply {
            addView(content); isVerticalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER
        }
        frame.addView(scroll, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        val bg = 0x141C30
        fun fade(down: Boolean) = View(this).apply {
            background = android.graphics.drawable.GradientDrawable(
                if (down) android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM
                else android.graphics.drawable.GradientDrawable.Orientation.BOTTOM_TOP,
                intArrayOf(bg, 0xB3000000.toInt() or bg, 0xF5000000.toInt() or bg))
            isClickable = false
        }
        val bottom = fade(true)
        val top = fade(false).apply { alpha = 0f }
        frame.addView(bottom, FrameLayout.LayoutParams(MATCH_PARENT, card.s(56), Gravity.BOTTOM))
        frame.addView(top, FrameLayout.LayoutParams(MATCH_PARENT, card.s(36), Gravity.TOP))
        chevron.alpha = 0.85f
        // A slow nudge, so the chevron is seen.
        val nudge = android.animation.ObjectAnimator.ofFloat(chevron, View.TRANSLATION_Y, 0f, card.s(5).toFloat()).apply {
            duration = 900L; repeatMode = android.animation.ValueAnimator.REVERSE; repeatCount = android.animation.ValueAnimator.INFINITE
            interpolator = android.view.animation.AccelerateDecelerateInterpolator()
        }
        fun update() {
            val more = scroll.canScrollVertically(1)
            bottom.animate().alpha(if (more) 1f else 0f).setDuration(200L).start()
            chevron.animate().alpha(if (more) 0.85f else 0f).setDuration(200L).start()
            top.animate().alpha(if (scroll.canScrollVertically(-1)) 1f else 0f).setDuration(200L).start()
            if (more && !nudge.isStarted) nudge.start() else if (!more) nudge.cancel()
        }
        scroll.setOnScrollChangeListener { _, _, _, _, _ -> update() }
        scroll.viewTreeObserver.addOnGlobalLayoutListener { update() }
        frame.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {}
            override fun onViewDetachedFromWindow(v: View) { nudge.cancel() }
        })
        return frame
    }

    /** A step of a quick action in a few words, for the list. */
    private fun quickStepName(step: QuickActions.Step): String = when (step.command) {
        "media.play" -> getString(R.string.quick_step_play)
        "media.pause" -> getString(R.string.quick_step_pause)
        "media.next" -> getString(R.string.quick_step_next)
        "media.previous" -> getString(R.string.quick_step_previous)
        "media.restart" -> getString(R.string.quick_step_restart)
        "media.show_queue" -> getString(R.string.quick_say_queue)
        "audio.volume_up" -> getString(R.string.quick_step_volume_up)
        "audio.volume_down" -> getString(R.string.quick_step_volume_down)
        "display.brightness_up" -> getString(R.string.quick_step_brighter)
        "display.brightness_down" -> getString(R.string.quick_step_darker)
        "audio.set_volume" -> getString(R.string.quick_step_volume, step.params.optInt("percent"))
        "display.set_brightness" -> getString(R.string.quick_step_brightness, step.params.optInt("percent"))
        "widget.show" -> getString(R.string.quick_step_widget,
            step.params.optString("name").let { if (it == WidgetControls.PLAYER) getString(R.string.quick_player) else it })
        "widget.hide" -> getString(R.string.quick_step_widget_hide)
        else -> step.command
    }

    private fun showWidgetHosts() {
        val widgets = WidgetControls.widgets.value.filter { it.hosts.requested.isNotEmpty() }
        val card = MuseCard(640)
        card.text(getString(R.string.settings_row_widget_hosts), 26, bold = true)
        if (widgets.isEmpty()) {
            card.text(getString(R.string.dialog_widget_hosts_none), 19, 0xD9FFFFFF.toInt(), top = 14)
        } else {
            card.text(getString(R.string.dialog_widget_hosts_list_lead), 17, 0x99FFFFFF.toInt(), top = 10)
            val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
            widgets.forEach { w ->
                list.addView(label(w.name, card.s(17), true).apply {
                    gravity = Gravity.START or Gravity.BOTTOM
                    setTextColor(0xFF8FA3CC.toInt())
                }, LinearLayout.LayoutParams(MATCH_PARENT, card.s(36)))
                w.hosts.requested.forEach { h ->
                    val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
                    row.addView(label(h, card.s(20)).apply {
                        gravity = Gravity.START or Gravity.CENTER_VERTICAL
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.MIDDLE
                    }, LinearLayout.LayoutParams(0, card.s(56), 1f))
                    val sw = museSwitch(h) { on -> uiScope.launch(Dispatchers.IO) { WidgetControls.decideHosts(w.name, listOf(h), on) } }
                    sw.isChecked = h in w.hosts.reachable
                    row.addView(sw, card.s(90), card.s(56))
                    list.addView(row)
                }
            }
            // A long list scrolls inside the card.
            val scroll = android.widget.ScrollView(this).apply { addView(list); isVerticalScrollBarEnabled = false }
            card.body.addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = card.s(6) })
            scroll.layoutParams = (scroll.layoutParams as LinearLayout.LayoutParams).apply {
                height = minOf(card.s(250), widgets.sumOf { card.s(36) + it.hosts.requested.size * card.s(56) })
            }
        }
        card.buttons(card.button(getString(R.string.cd_close), true) { card.dialog.dismiss() })
        card.show(cancelable = true)
    }

    /** All notices on or off, and each app that has sent one. */
    /**
     * The iPhone's notifications, laid out as the quick actions are: headed groups in one list that
     * scrolls with the fade and chevron, and the close button below.
     */
    private fun showPhoneNotices() {
        val card = MuseCard(680)
        card.body.setPadding(card.s(36), card.s(22), card.s(36), card.s(20))
        card.text(getString(R.string.settings_row_phone_notices), 24, bold = true)
        val cl = CardList(card)
        val list = cl.list
        fun heading(text: String) = cl.heading(text)
        fun note(text: String) = cl.note(text)
        fun entry(title: String, detail: String, trailing: View, trailingW: Int, leading: View? = null) =
            cl.entry(title, detail, trailing, trailingW, leading)
        val apps = PhoneNotices.apps.value
        val appRows = mutableListOf<View>()

        heading(getString(R.string.dialog_phone_notices_heading_show))
        val allSwitch = museSwitch(getString(R.string.dialog_phone_notices_all)) { on ->
            PhoneNotices.setEnabled(on)
            appRows.forEach { it.alpha = if (on) 1f else 0.4f }
        }
        allSwitch.isChecked = PhoneNotices.enabled.value
        entry(getString(R.string.dialog_phone_notices_all), "", allSwitch, card.s(90))

        heading(getString(R.string.dialog_phone_notices_heading_apps))
        if (apps.isEmpty()) {
            // The hint about sharing only until the iPhone has shared once.
            note(getString(if (PhoneNotices.everShared()) R.string.dialog_phone_notices_none_yet else R.string.dialog_phone_notices_none))
        } else {
            note(getString(R.string.dialog_phone_notices_lead))
            val icons = PhoneNotices.icons.value
            val badges = mutableMapOf<String, FrameLayout>()
            apps.forEach { app ->
                val sw = museSwitch(app.name) { on -> PhoneNotices.setAppOn(app.id, on) }
                sw.isChecked = app.on
                val badge = appBadge(app.id, app.name, icons[app.id], 18, card.s(8).toFloat())
                badges[app.id] = badge
                entry(app.name, "", sw, card.s(90), badge)
                appRows += list.getChildAt(list.childCount - 1)
            }
            // Icons that arrive while the list is open take their place.
            val watch = uiScope.launch {
                PhoneNotices.icons.collect { got ->
                    badges.forEach { (id, b) ->
                        val bmp = got[id] ?: return@forEach
                        b.findViewWithTag<ImageView>(NOTICE_ICON)?.let { if (it.drawable == null) showNoticeIcon(it, bmp) }
                    }
                }
            }
            card.dialog.setOnDismissListener { watch.cancel() }
            PhoneNotices.loadIcons(apps.map { it.id })
            appRows.forEach { it.alpha = if (allSwitch.isChecked) 1f else 0.4f }
        }

        val chevron = ImageView(this).apply { setImageResource(R.drawable.ic_chevron_down) }
        card.body.addView(scrollWithHints(list, card, chevron), LinearLayout.LayoutParams(MATCH_PARENT, card.s(314)).apply { topMargin = card.s(4) })
        card.buttons(card.button(getString(R.string.cd_close), true) { card.dialog.dismiss() }, centre = chevron, top = 10)
        card.show(cancelable = true)
    }

    /** Leads someone through saying the wake word a number of times. */
    private inner class VoiceCard {
        private var card: MuseCard? = null
        private lateinit var phrase: TextView
        private lateinit var lead: TextView
        private lateinit var count: TextView
        private lateinit var hint: TextView

        fun follow(session: VoiceEnrollment.Session?) {
            if (session == null) { card?.dialog?.dismiss(); return }
            lastInteractionMs = SystemClock.elapsedRealtime()
            if (card == null) open()
            phrase.text = getString(R.string.voice_phrase, session.phrase)
            val near = session.place == VoiceEnrollment.Place.NEAR
            lead.text = getString(if (session.varied) { if (near) R.string.voice_varied else R.string.voice_varied_across } else if (near) R.string.voice_near else R.string.voice_across)
            count.text = getString(R.string.voice_count, session.done, session.needed)
            hint.text = getString(if (session.finished) R.string.voice_done else when (session.hint) {
                VoiceEnrollment.Hint.SAY_IT -> R.string.voice_say_it
                VoiceEnrollment.Hint.HEARD -> if (session.changed) R.string.voice_heard_next else R.string.voice_heard
                VoiceEnrollment.Hint.SHORT -> R.string.voice_short
                VoiceEnrollment.Hint.LONG -> R.string.voice_long
                VoiceEnrollment.Hint.TOO_LOUD -> R.string.voice_too_loud
            })
            val good = session.finished || session.hint == VoiceEnrollment.Hint.HEARD
            hint.setTextColor(if (good) mint else 0xD9FFFFFF.toInt())
            if (session.finished) uiScope.launch { delay(2_500); if (VoiceRecorder.enrollment.session.value == session) VoiceRecorder.enrollment.end() }
        }

        private fun open() {
            val c = MuseCard(680)
            card = c
            c.text(getString(R.string.voice_title), 22, 0xB3FFFFFF.toInt(), bold = true)
            phrase = c.text("", 34, bold = true, top = 14)
            lead = c.text("", 20, 0xD9FFFFFF.toInt(), top = 10)
            val row = LinearLayout(this@MainActivity).apply { gravity = Gravity.CENTER_VERTICAL }
            count = label("", c.s(26), true)
            hint = label("", c.s(20)).apply { gravity = Gravity.START }
            row.addView(count, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
            row.addView(hint, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = c.s(20) })
            c.body.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = c.s(20) })
            c.buttons(c.button(getString(R.string.dialog_cancel), false) { c.dialog.dismiss() })
            // However the card goes, the recording ends with it.
            c.dialog.setOnDismissListener { card = null; VoiceRecorder.enrollment.end() }
            c.show(cancelable = false)
        }
    }

    private val voiceCard = VoiceCard()

    private var wakeAskDialog: android.app.Dialog? = null

    /** The owner's voice goes to Muse, or their own wake word comes into use, only with a press here. */
    private fun askWakeWord(question: WakeAsk.Question?) {
        wakeAskDialog?.dismiss()
        wakeAskDialog = null
        if (question == null) return
        if (MuseRoomsRuntime.state.value.resting) MuseRoomsRuntime.setResting(false)
        lastInteractionMs = SystemClock.elapsedRealtime()
        val send = question.what == WakeAsk.What.SEND
        val card = MuseCard(680)
        wakeAskDialog = card.dialog
        var pressed = false
        // Whatever takes the card away is a no, unless the button was pressed: then the PIN may still be asked for.
        card.dialog.setOnDismissListener { if (!pressed) WakeAsk.answer(question, false) }
        card.text(getString(if (send) R.string.wake_send_title else R.string.wake_use_title, question.phrase), 26, bold = true)
        card.text(getString(if (send) R.string.wake_send_lead else R.string.wake_use_lead, question.phrase), 20, 0xD9FFFFFF.toInt(), top = 14)
        card.buttons(card.button(getString(R.string.dialog_cancel), false) { card.dialog.dismiss() },
            card.button(getString(if (send) R.string.wake_send_yes else R.string.wake_use_yes), true) {
                pressed = true
                card.dialog.dismiss()
                withOwner { WakeAsk.answer(question, true) }
            })
        card.show(cancelable = false)
    }

    private var recordCallsDialog: android.app.Dialog? = null

    /** Recording touches the other person too: said before it is turned on. */
    private fun askRecordCalls() {
        if (recordCallsDialog?.isShowing == true) return
        if (MuseRoomsRuntime.state.value.resting) MuseRoomsRuntime.setResting(false)
        lastInteractionMs = SystemClock.elapsedRealtime()
        val card = MuseCard(680)
        recordCallsDialog = card.dialog
        var pressed = false
        // Whatever takes the card away is a no, unless the button was pressed: then the PIN may still be asked for.
        card.dialog.setOnDismissListener { if (!pressed) RecordAsk.question.value?.let { RecordAsk.answer(it, false) } }
        card.text(getString(R.string.dialog_record_calls_title), 26, bold = true)
        card.text(getString(R.string.dialog_record_calls_lead), 20, 0xD9FFFFFF.toInt(), top = 14)
        card.buttons(card.button(getString(R.string.dialog_cancel), false) { card.dialog.dismiss() },
            card.button(getString(R.string.dialog_record_calls_on), true) {
                // Muse's question sets it itself.
                val question = RecordAsk.question.value
                pressed = true
                card.dialog.dismiss()
                withOwner(question, onCancel = { question?.let { RecordAsk.answer(it, false) } }) {
                    if (question != null) RecordAsk.answer(question, true) else MuseRoomsRuntime.setRecordCalls(true)
                }
            })
        card.show(cancelable = true)
    }

    /** What of the iPhone Muse may see: each asked about when Muse wants it; "from now on" can be taken back here. */
    private fun showMuseAccess() {
        val card = MuseCard(680)
        card.body.setPadding(card.s(36), card.s(22), card.s(36), card.s(20))
        card.text(getString(R.string.settings_row_muse_access), 24, bold = true)
        val cl = CardList(card)
        cl.note(getString(R.string.dialog_muse_access_lead))
        fun access(what: MuseReads, title: Int) {
            val always = what in MuseReadGate.always.value
            val undo = if (always) cl.pill(getString(R.string.dialog_muse_access_undo)) else View(this)
            val state = cl.entry(getString(title), getString(if (always) R.string.dialog_muse_access_always else R.string.dialog_muse_access_ask),
                undo, if (always) card.s(110) else 0)
            undo.setOnClickListener {
                MuseReadGate.setAlways(what, false)
                state?.text = getString(R.string.dialog_muse_access_ask)
                undo.visibility = View.INVISIBLE
            }
        }
        access(MuseReads.NOTICES, R.string.dialog_muse_access_notices)
        access(MuseReads.CALLS, R.string.dialog_muse_access_calls)
        // Only an Echo Show set up to take the phone's calls has its contacts.
        if (ContactList(this).allowed) access(MuseReads.CONTACTS, R.string.dialog_muse_access_contacts)
        access(MuseReads.NEARBY, R.string.dialog_muse_access_nearby)
        access(MuseReads.LIGHT, R.string.dialog_muse_access_light)
        if (MuseRoomsRuntime.echoPhone != null) access(MuseReads.RECORDINGS, R.string.dialog_muse_access_recordings)

        cl.heading(getString(R.string.dialog_muse_access_heading_kept))
        // Clearing asks twice, in place: the button itself turns into the question.
        fun kept(title: Int, counted: Int, count: Int, clear: () -> Unit) {
            fun words(n: Int) = resources.getQuantityString(counted, n, n)
            var asked = false
            var state: TextView? = null
            val forget = cl.pill(getString(R.string.dialog_muse_access_forget)).apply { setPadding(card.s(18), 0, card.s(18), 0) }
            fun done() { forget.isEnabled = false; forget.alpha = 0.4f }
            forget.setOnClickListener {
                lastInteractionMs = SystemClock.elapsedRealtime()
                if (!asked) {
                    asked = true
                    forget.text = getString(R.string.dialog_muse_access_forget_confirm)
                } else {
                    clear()
                    forget.text = getString(R.string.dialog_muse_access_forgotten)
                    done()
                    state?.text = words(0)
                }
            }
            if (count == 0) done()
            state = cl.entry(getString(title), words(count), forget, WRAP_CONTENT)
        }
        kept(R.string.dialog_muse_access_kept, R.plurals.dialog_muse_access_kept_count, PhoneNotices.logSize(), PhoneNotices::forgetLog)
        if (MuseRoomsRuntime.echoPhone != null) CallSummary.recordings(this).let { r ->
            kept(R.string.dialog_muse_access_recordings, R.plurals.dialog_muse_access_recordings_count, r.list().size, r::clear)
        }

        val chevron = ImageView(this).apply { setImageResource(R.drawable.ic_chevron_down) }
        card.body.addView(scrollWithHints(cl.list, card, chevron), LinearLayout.LayoutParams(MATCH_PARENT, card.s(314)).apply { topMargin = card.s(4) })
        card.buttons(card.button(getString(R.string.cd_close), true) { card.dialog.dismiss() }, centre = chevron, top = 10)
        card.show(cancelable = true)
    }

    private fun AlertDialog.Builder.showChatDialog() {
        chatDialog = show().apply {
            getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(mint)
            getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(Color.WHITE)
            getButton(AlertDialog.BUTTON_NEUTRAL).setTextColor(mint)
            setOnDismissListener { if (chatDialog === it) chatDialog = null }
        }
    }

    private fun showChatPicker() {
        val state = MuseRoomsRuntime.state.value
        val chats = state.chats ?: return
        val keys = listOf(ChatTargets.MAIN) + chats.threads.keys
        val mainLabel = getString(R.string.chat_main)
        val labels = (listOf(mainLabel) + chats.threads.keys.map {
            if (it == mainLabel) "$it (${getString(R.string.chat_side_label)})" else it
        }).toTypedArray()
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(getString(R.string.dialog_chat_picker_title))
            .setSingleChoiceItems(labels, keys.indexOf(chats.selected)) { dialog, index ->
                dialog.dismiss()
                applyChat(state.pairedOwnerKey, keys[index])
            }
            .setNeutralButton(getString(R.string.dialog_chat_new_button)) { _, _ -> showNewChat(state.pairedOwnerKey) }
            .setNegativeButton(getString(R.string.dialog_cancel), null)
            .showChatDialog()
    }

    /** [text] on a button that opens a list. */
    private fun dropdown(text: String): String = getString(R.string.dropdown_label, text)

    /** What changed in each version, for the owner. */
    private fun showWhatsNew() {
        val card = MuseCard(680)
        card.body.setPadding(card.s(36), card.s(22), card.s(36), card.s(20))
        card.text(getString(R.string.settings_row_whats_new), 24, bold = true)
        val cl = CardList(card)
        io.github.muserooms.service.WhatsNew.run { forPeople(read(this@MainActivity)) }.forEach { v ->
            cl.heading(if (v.released) versionAndDay(v.name, v.date) else v.name)
            v.changes.forEach { cl.point(it.text) }
        }
        val chevron = ImageView(this).apply { setImageResource(R.drawable.ic_chevron_down) }
        card.body.addView(scrollWithHints(cl.list, card, chevron), LinearLayout.LayoutParams(MATCH_PARENT, card.s(314)).apply { topMargin = card.s(4) })
        card.buttons(card.button(getString(R.string.cd_close), true) { card.dialog.dismiss() }, centre = chevron, top = 10)
        card.show(cancelable = true)
    }

    private fun updateNotice(): String =
        AppUpdater.available.value?.let { getString(R.string.standby_update_available, it.version) } ?: ""

    /** "v1.0.0 (2026/12/28)" in the screen's language; the version alone without a day. */
    private fun versionAndDay(version: String, day: String): String {
        val date = runCatching { java.time.LocalDate.parse(day) }.getOrNull() ?: return "v$version"
        val text = date.format(java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM)
            .withLocale(resources.configuration.locales[0]))
        return getString(R.string.settings_version_day, version, text)
    }

    private val renderUpdateAgain = Runnable { renderUpdate() }

    private fun renderUpdate() {
        if (!::updateStatus.isInitialized) return
        val u = AppUpdater
        val found = u.available.value
        updateStatus.text = when {
            u.working.value -> getString(R.string.settings_update_checking)
            found != null -> getString(R.string.settings_update_available, versionAndDay(found.version, found.date))
            else -> getString(R.string.settings_update_latest,
                versionAndDay(io.github.muserooms.BuildConfig.VERSION_NAME, io.github.muserooms.BuildConfig.BUILD_DATE))
        }
        updateStatus.setTextColor(if (found != null) Color.WHITE else 0xFFB4C1DF.toInt())
        // Check whenever nothing runs; Update only with a newer version and where it can install
        // (a release build as the device owner).
        val idle = !u.working.value
        // Once a minute at most: the button comes back by itself.
        val wait = u.checkAgainInMs()
        checkButton.removeCallbacks(renderUpdateAgain)
        if (wait > 0) checkButton.postDelayed(renderUpdateAgain, wait)
        val mayCheck = idle && wait == 0L
        checkButton.isEnabled = mayCheck
        checkButton.alpha = if (mayCheck) 1f else 0.45f
        val usable = idle && found != null && u.canUpdate()
        updateButton.isEnabled = usable
        updateButton.alpha = if (usable) 1f else 0.45f
        val on = u.autoOn.value
        autoRepeatButton.text = dropdown(getString(if (on) R.string.settings_auto_update_daily else R.string.settings_auto_update_off))
        autoUpdateButton.text = dropdown(getString(R.string.settings_auto_update_at, u.autoHour.value))
        // A build that cannot install by itself (built here, or not the device owner) offers neither;
        // the hour matters only while it is on.
        val can = u.canUpdate()
        autoRepeatButton.isEnabled = can
        autoRepeatButton.alpha = if (can) 1f else 0.45f
        autoUpdateButton.isEnabled = can && on
        autoUpdateButton.alpha = if (can && on) 1f else 0.45f
    }

    private fun onUpdateButton() {
        val found = AppUpdater.available.value ?: return
        if (!AppUpdater.canUpdate()) { showCommandResult(getString(R.string.settings_update_cannot)); return }
        showCommandResult(getString(R.string.settings_update_started, found.version))
        MuseRoomsRuntime.updateAppAsync()
    }

    private fun onCheckButton() {
        val u = AppUpdater
        uiScope.launch {
            val r = runCatching { withContext(Dispatchers.IO) { u.check() } }
            showCommandResult(when {
                r.isFailure -> getString(R.string.settings_update_failed)
                r.getOrNull() == null -> getString(R.string.settings_update_none)
                else -> r.getOrNull()!!.let { getString(R.string.settings_update_available, versionAndDay(it.version, it.date)) }
            })
        }
    }

    /** What wakes Muse: "Hey Muse", or the word learned from the owner's voice. */
    private fun showWakeWordPicker() {
        val words = WakeWords.state.value
        val labels = listOfNotNull(WakeWords.HEY_MUSE, words.own).map { getString(R.string.settings_wake_quoted, it) }.toTypedArray()
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(getString(R.string.settings_row_wake_word))
            .setSingleChoiceItems(labels, if (words.useOwn) 1 else 0) { dialog, index ->
                dialog.dismiss()
                MuseRoomsRuntime.useOwnWakeWord(index == 1)
            }
            .setNegativeButton(getString(R.string.dialog_cancel), null)
            .showChatDialog()
    }

    /** Off or daily: whether a newer version installs by itself at the set hour. */
    private fun showAutoRepeatPicker() {
        val labels = arrayOf(getString(R.string.settings_auto_update_off), getString(R.string.settings_auto_update_daily))
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(getString(R.string.settings_row_auto_update))
            .setSingleChoiceItems(labels, if (AppUpdater.autoOn.value) 1 else 0) { dialog, index ->
                dialog.dismiss()
                AppUpdater.setAutoOn(index == 1)
                renderUpdate()
            }
            .setNegativeButton(getString(R.string.dialog_cancel), null)
            .showChatDialog()
    }

    /** The hour of the day a newer version installs by itself (not during a call). */
    private fun showAutoUpdatePicker() {
        val u = AppUpdater
        val hours = (0..23).toList()
        val labels = hours.map { getString(R.string.settings_auto_update_at, it) }.toTypedArray()
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(getString(R.string.dialog_auto_update_title))
            .setSingleChoiceItems(labels, hours.indexOf(u.autoHour.value).coerceAtLeast(0)) { dialog, index ->
                dialog.dismiss()
                u.setAutoHour(hours[index])
                renderUpdate()
            }
            .setNegativeButton(getString(R.string.dialog_cancel), null)
            .showChatDialog()
    }

    /** A settings switch: Muse blue with a white knob when on, a dim grey track when off. */
    private fun museSwitch(description: String, onChange: (Boolean) -> Unit) = android.widget.Switch(this).apply {
        contentDescription = description
        // On reads at a glance: Muse blue with a white knob; off is a dim grey track.
        thumbTintList = android.content.res.ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()), intArrayOf(Color.WHITE, 0xFFB0B6C0.toInt()))
        // The stock track is see-through, which sinks any tint; a solid pill of our own instead.
        fun pill(color: Int) = android.graphics.drawable.GradientDrawable().apply {
            setColor(color)
            cornerRadius = 17f
            setSize(76, 34)
        }
        trackDrawable = android.graphics.drawable.StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_checked), pill(MUSE_BLUE))
            addState(intArrayOf(), pill(0x40FFFFFF))
        }
        switchMinWidth = 76
        setOnClickListener { onChange(isChecked) }
    }

    /** Picks the device the switch waits for; [turnOn] also turns the switch on once one is picked. */
    private fun showPhonePicker(turnOn: Boolean) {
        val phones = MuseRoomsRuntime.bondedPhones()
        val current = MuseRoomsRuntime.phoneAddress()
        val labels = phones.map { it.name }.toTypedArray()
        val checked = phones.indexOfFirst { it.address.equals(current, ignoreCase = true) }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(getString(R.string.dialog_phone_title))
            .apply { if (phones.isEmpty()) setMessage(getString(R.string.dialog_phone_empty)) }
            .setSingleChoiceItems(labels, checked) { dialog, index ->
                dialog.dismiss()
                MuseRoomsRuntime.setPhone(phones[index])
                if (turnOn) MuseRoomsRuntime.setPhoneRequired(true)
            }
            // Pair a phone first in the Bluetooth settings; it then shows in this list.
            .setNeutralButton(getString(R.string.dialog_phone_bluetooth_settings)) { _, _ ->
                startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            }
            .setNegativeButton(getString(R.string.dialog_cancel), null)
            .showChatDialog()
    }

    private fun showNewChat(owner: String) {
        val input = EditText(this).apply {
            hint = getString(R.string.dialog_new_chat_hint)
            setSingleLine()
        }
        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(getString(R.string.dialog_new_chat_title))
            .setMessage(getString(R.string.dialog_new_chat_message, getString(R.string.chat_first_message)))
            .setView(FrameLayout(this).apply {
                setPadding(24, 8, 24, 0)
                addView(input, MATCH_PARENT, WRAP_CONTENT)
            })
            .setPositiveButton(getString(R.string.dialog_new_chat_confirm)) { _, _ -> applyChat(owner, input.text.toString(), ChatAction.CREATE_AND_SELECT) }
            .setNegativeButton(getString(R.string.dialog_cancel), null)
            .showChatDialog()
    }

    private fun applyChat(owner: String, name: String, action: ChatAction = ChatAction.SELECT) {
        uiScope.launch {
            try {
                MuseRoomsRuntime.changeChat(owner, name, action)
            } catch (e: CommandFailure) {
                Toast.makeText(this@MainActivity, e.message, Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun showTokenInputDialog() {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), dp(6))
        }
        val counterText = TextView(this).apply {
            text = getString(R.string.dialog_token_counter_initial)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setTextColor(0xFF94A3B8.toInt())
        }
        val input = EditText(this).apply {
            hint = "mgst_..."
            setText("mgst_")
            setSelection(text.length)
            typeface = Typeface.MONOSPACE
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            // Hidden like a password, and kept out of the keyboard's learning.
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI or EditorInfo.IME_ACTION_DONE or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
            setSingleLine(true)
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) {
                    val str = s?.toString()?.trim() ?: ""
                    val ok = GadgetStateStore.isValidSdkToken(str)
                    counterText.text = getString(
                        if (ok) R.string.dialog_token_counter_valid else R.string.dialog_token_counter_progress,
                        str.length,
                    )
                    counterText.setTextColor(if (ok) 0xFF34D399.toInt() else 0xFF94A3B8.toInt())
                }
            })
        }
        container.addView(counterText)
        container.addView(input)

        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(getString(R.string.dialog_token_title))
            .setView(container)
            .setPositiveButton(getString(R.string.dialog_save)) { _, _ ->
                val res = MuseRoomsRuntime.setSdkToken(input.text.toString())
                if (res.isFailure) {
                    val errMsg = when (val ex = res.exceptionOrNull()) {
                        is IllegalArgumentException, null -> getString(R.string.dialog_token_error_fallback)
                        else -> ex.message ?: getString(R.string.dialog_token_error_fallback)
                    }
                    AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setTitle(getString(R.string.dialog_token_error_title))
                        .setMessage(errMsg)
                        .setPositiveButton(getString(R.string.dialog_retry_input)) { _, _ -> showTokenInputDialog() }
                        .setNegativeButton(getString(R.string.dialog_cancel), null)
                        .show()
                }
            }
            .setNegativeButton(getString(R.string.dialog_cancel), null)
            .show()
    }

    private lateinit var clockSizeChoice: SegmentedChoice
    private lateinit var clock: StandbyClock

    private fun readClock() = StandbyClock(
        enabled = displayPrefs.getBoolean(PREF_CLOCK, true),
        seconds = displayPrefs.getBoolean(PREF_SECONDS, false),
        large = displayPrefs.getBoolean(PREF_LARGE, false),
    )

    private fun saveClock(key: String, value: Boolean) {
        displayPrefs.edit().putBoolean(key, value).apply()
        clock = readClock()
        clockSizeChoice.choose(if (clock.large) 1 else 0)
        chromeLaidOut = false
        layoutChrome()
        restartClock()
    }

    private fun restartClock() {
        clockJob?.cancel()
        if (!clock.enabled) return
        clockJob = uiScope.launch {
            while (isActive) {
                updateClockText()
                delay(clock.delayMillis(System.currentTimeMillis()))
            }
        }
    }

    private fun fitDate() {
        dateTextView.apply {
            textScaleX = 1f
            if (text.isNotEmpty()) textScaleX = minOf(1f, (layoutParams.width - 4) / paint.measureText(text.toString()))
        }
    }

    private fun updateClockText() {
        if (!::clockTextView.isInitialized || !clock.enabled) return
        val now = MuseRoomsRuntime.state.value.previewTime ?: LocalDateTime.now()
        val timeText = clock.time(now)
        val dateText = dateFormat.format(now)
        if (clockTextView.text.toString() != timeText) {
            clockTextView.text = timeText
        }
        if (dateTextView.text.toString() != dateText) {
            dateTextView.text = dateText
            fitDate()
        }
    }

    private var followLastMs = 0L

    /**
     * Eases the captions toward their newest line, frame by frame. Words arrive in many small
     * pieces; restarting an animation for each one moved the text in jerky steps, while this
     * follower simply keeps going toward the latest end and settles there.
     */
    private val captionFollow = object : Runnable {
        override fun run() {
            if (userScrolledUp) return
            val target = captionBottom()
            val y = captionScrollView.scrollY
            val d = target - y
            if (kotlin.math.abs(d) <= 1) {
                captionScrollView.scrollTo(0, target)
                followLastMs = 0L
                return
            }
            val now = SystemClock.uptimeMillis()
            val dt = if (followLastMs == 0L) 16L else (now - followLastMs).coerceIn(1L, 64L)
            followLastMs = now
            val k = 1f - kotlin.math.exp(-dt / CAPTION_FOLLOW_TAU_MS)
            var step = (d * k).toInt()
            if (step == 0) step = if (d > 0) 1 else -1
            captionScrollView.scrollTo(0, y + step)
            captionScrollView.postOnAnimation(this)
        }
    }

    private fun captionBottom(): Int {
        val child = captionScrollView.getChildAt(0) ?: return 0
        return (child.height + captionScrollView.paddingTop + captionScrollView.paddingBottom -
            captionScrollView.height).coerceAtLeast(0)
    }

    /** Where the captions are scrolled to when their first line sits at the top of the card. */
    private fun captionWordsTop(): Int = (captionTextView.paddingTop - CAPTION_TOP_INSET_PX).coerceAtLeast(0)

    /** The button shares its row with the countdown line, which steps aside while it shows. */
    private fun showJumpLatest(show: Boolean) {
        jumpLatestBtn.fadeTo(show, ms = 240L)
        callHeaderText.animate().alpha(if (show) 0f else CALL_HEADER_ALPHA).setDuration(160L).start()
    }

    /** A new call starts without the button, with no fade left over from the last one. */
    private fun resetJumpLatest() {
        jumpLatestBtn.animate().cancel()
        jumpLatestBtn.visibility = View.GONE
        fadeTargets[jumpLatestBtn] = false
        callHeaderText.animate().cancel()
        callHeaderText.alpha = CALL_HEADER_ALPHA
    }

    private fun glideToLatest() {
        captionScrollView.removeCallbacks(captionFollow)
        followLastMs = 0L
        captionScrollView.postOnAnimation(captionFollow)
    }

    private fun scheduleAutoScrollResume() {
        lastAutoScrollResetJob?.cancel()
        lastAutoScrollResetJob = uiScope.launch {
            delay(4000L)
            userScrolledUp = false
            showJumpLatest(false)
            captionScrollView.post { glideToLatest() }
        }
    }

    private var lastAppliedDimBrightness: Boolean? = null
    // The error the red frame last flashed for, and when it started.
    private var errorFrameKey: String? = null
    private var lastPreviewTime: LocalDateTime? = null
    private var errorFrameSinceMs = 0L

    // Auto night mode: dim after the standby screen has been idle for a while.
    private lateinit var autoDimChoice: SegmentedChoice
    private lateinit var silenceChoice: SegmentedChoice
    private lateinit var sceneSizeChoice: SegmentedChoice
    private val displayPrefs by lazy { getSharedPreferences("display", MODE_PRIVATE) }
    private var lastInteractionMs = SystemClock.elapsedRealtime()
    private var autoDimmed = false
    /** The notices on screen, so only a new one wakes the screen. */
    private var noticeUidsSeen = emptySet<Int>()
    /** When the phone's music last stopped, for Muse's music loop to ride out a short stop. */
    private var musicStoppedAt = -MUSIC_LOOP_GRACE_MS
    /** A notice or a ringing iPhone woke the screen from rest: whether that rest listened for "Hey Muse", and when. */
    private var phoneWokeRest: Boolean? = null
    private var phoneWokeAt = 0L
    /** A call wakes the screen once, when it comes; resting again during it is the owner's choice. */
    private val callArrival = CallArrival()

    /** The phone has something to show: the screen wakes from rest. */
    private fun wakeForPhone() {
        val st = MuseRoomsRuntime.state.value
        if (!st.resting) return
        phoneWokeRest = st.restListens
        autoDimmed = false
        lastInteractionMs = SystemClock.elapsedRealtime()
        phoneWokeAt = lastInteractionMs
        MuseRoomsRuntime.setResting(false)
    }

    /**
     * Once the notices are gone and the iPhone no longer rings, the screen goes back to the rest it
     * was in, unless somebody touched it since.
     */
    private fun restAfterPhone() {
        val listens = phoneWokeRest ?: return
        val st = MuseRoomsRuntime.state.value
        if (noticeUidsSeen.isNotEmpty() || st.callFace != null) return
        phoneWokeRest = null
        if (lastInteractionMs == phoneWokeAt && !st.resting &&
            st.effectiveStage == ScreenStage.STANDBY && st.callPhase == CallPhase.IDLE) {
            autoDimmed = listens
            MuseRoomsRuntime.setResting(true, listens = listens)
        }
    }

    /** A new notice wakes the screen from rest, once. */
    private fun wakeForNotices(list: List<io.github.muserooms.service.PhoneNotice>) {
        val ids = list.mapTo(HashSet()) { it.uid }
        val fresh = !noticeUidsSeen.containsAll(ids)
        noticeUidsSeen = ids
        if (fresh) wakeForPhone() else if (ids.isEmpty()) restAfterPhone()
    }
    private var swallowTouch = false

    private fun autoDimEnabled() = displayPrefs.getBoolean(PREF_AUTO_DIM_ENABLED, true)
    private fun autoDimMinutes() = displayPrefs.getInt(PREF_AUTO_DIM_MINUTES, AUTO_DIM_DEFAULT_MINUTES)

    /** The settings, the passcode pad or a question covers the home screen. */
    private fun covered() = settingsOverlay.visibility == View.VISIBLE || pinOverlay != null || shownCards.any { it.isShowing }

    /**
     * A page in the browser plays with sound. The phone's music plays there too as far as Android tells, so
     * with that on it cannot be known.
     */
    private fun pagePlays(): Boolean = musePanel.isOpen &&
        !BluetoothMusic.state.value.let { it.active && it.playback == "playing" } &&
        getSystemService(AudioManager::class.java)?.isMusicActive == true

    /** Called every second: does what [IdleScreen] says for the time nobody touched the screen. */
    private fun autoDimTick() {
        val st = MuseRoomsRuntime.state.value
        val now = SystemClock.elapsedRealtime()
        // Not while something goes on that needs no touch: a conversation, the setup, pairing, recording the wake word.
        val idle = st.effectiveStage == ScreenStage.STANDBY && !st.pairingWindowOpen && !VoiceRecorder.enrollment.active
        if (!idle) {
            if (now - lastInteractionMs > 5_000L) android.util.Log.i("MuseRoomsRest", "idle timer reset: busy (${st.effectiveStage} ${st.callPhase})")
            lastInteractionMs = now
            if (autoDimmed) restoreFromAutoDim()
            return
        }
        val restMs = if (autoDimEnabled() && !st.resting && !autoDimmed && st.callFace == null) autoDimMinutes() * 60_000L else null
        when (IdleScreen.step(now - lastInteractionMs, restMs, musePanel.isOpen, pagePlays(), covered())) {
            IdleScreen.Step.NONE -> Unit
            IdleScreen.Step.CLOSE_PAGE -> SpaceControls.close()
            IdleScreen.Step.CLOSE_COVERS -> {
                android.util.Log.i("MuseRoomsRest", "closing what was left open")
                closeCovers()
            }
            IdleScreen.Step.REST -> {
                // After a while untouched Muse goes to sleep, as with the top button, but still hears its name.
                autoDimmed = true
                android.util.Log.i("MuseRoomsRest", "resting after ${autoDimMinutes()} idle minutes")
                MuseRoomsRuntime.setResting(true, listens = true)
            }
        }
    }

    /** Wakes from an idle rest; a rest from the top button is left to the button or a touch. */
    private fun restoreFromAutoDim() {
        autoDimmed = false
        lastInteractionMs = SystemClock.elapsedRealtime()
        if (MuseRoomsRuntime.state.value.restListens) MuseRoomsRuntime.setResting(false)
    }
    private var lastRenderedStage: ScreenStage? = null

    /**
     * Whether the call screen is up. Right after the wake word the home screen stays as it
     * is, with only the edge glow listening; the call screen comes in once there is
     * something to show (Muse thinking or speaking, captions, video) or the owner taps.
     */
    private var callEngaged = false
    private var callTurned = false
    private var engageAt = 0L

    /** True while a new error is in its first [ERROR_FRAME_MS]; later it schedules a render to turn the frame off. */
    private fun errorFrameOn(st: MuseRoomsUiState): Boolean {
        val key = if (st.errorSeverity == ErrorSeverity.NONE) null else "${st.errorSeverity}|${st.errorMessage}"
        val now = SystemClock.elapsedRealtime()
        if (key != errorFrameKey) {
            errorFrameKey = key
            errorFrameSinceMs = now
            if (key != null) perimeterView.postDelayed({ renderState(MuseRoomsRuntime.state.value) }, ERROR_FRAME_MS + 50)
        }
        return errorFrameShows(key != null, errorFrameSinceMs, now)
    }

    private fun renderState(st: MuseRoomsUiState) {
        // A delayed re-render may still arrive after onDestroy.
        if (isDestroyed) return
        if (st.previewTime != lastPreviewTime) { lastPreviewTime = st.previewTime; updateClockText() }
        // A card that has just appeared gets its glass at once, not on the next second.
        perimeterView.post { refreshGlasses() }
        val stage = st.effectiveStage
        // The link came back while another screen showed: the next outage counts from its own start.
        if (offlineSince != 0L && st.linkConnected) {
            offlineSince = 0L
            talk.removeCallbacks(offlineTick)
        }
        if (st.callPhase == CallPhase.IDLE || stage != ScreenStage.CALL) { callEngaged = false; engageAt = 0L }
        // Muse calling and nobody has answered: the ring card, not the conversation.
        else if (st.museCalling) { callEngaged = false; engageAt = 0L }
        // A word with Muse in a phone call: the call's card stays, with the way back to it.
        else if (st.phoneHeld) { callEngaged = false; engageAt = 0L }
        // Whether to call someone: the call card takes the conversation's place until the owner answers.
        else if (CallOut.card.value != null) { callEngaged = false; engageAt = 0L }
        // The answer to Muse's call: the conversation opens on the right at once, and closes when it ends.
        else if (st.museCallTalk) callEngaged = true
        else if (st.videoCallEnabled) callEngaged = true
        // A short request Muse may run as a quick action: the card waits; the call may just close.
        else if (st.quickPending) engageAt = 0L
        else if (!callEngaged && (st.callPhase == CallPhase.THINKING || st.callPhase == CallPhase.SPEAKING ||
                st.transcriptText.isNotBlank())) {
            // A short wait first: "Hey Muse ... never mind" ends the call within it, so the card
            // does not open just to close.
            val now = SystemClock.uptimeMillis()
            if (engageAt == 0L) {
                engageAt = now + ENGAGE_DELAY_MS
                rootFrame.postDelayed({ renderState(MuseRoomsRuntime.state.value) }, ENGAGE_DELAY_MS + 16)
            } else if (now >= engageAt) callEngaged = true
        }
        val callShown = stage == ScreenStage.CALL && callEngaged
        val homeLook = stage == ScreenStage.STANDBY || (stage == ScreenStage.CALL && !callEngaged)
        if (stage != ScreenStage.STANDBY || !st.isPaired) chatDialog?.dismiss()
        if (stage != lastRenderedStage) {
            lastRenderedStage = stage
            applyImmersiveFullscreen()
            if (stage == ScreenStage.CALL) {
                settingsOverlay.visibility = View.GONE  // inside renderState: no re-render
                userScrolledUp = false
                resetJumpLatest()
                lastLiveVideoW = 0
                lastLiveVideoH = 0
            }
        }
        val applyLowBrightness = (st.resting && stage == ScreenStage.STANDBY) && stage != ScreenStage.CALL
        dimScrimView.visibility = if (applyLowBrightness) View.VISIBLE else View.GONE
        if (lastAppliedDimBrightness != applyLowBrightness) {
            lastAppliedDimBrightness = applyLowBrightness
            val lp = window.attributes
            lp.screenBrightness = if (applyLowBrightness) Sensors.RESTING_PERCENT / 100f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            window.attributes = lp
        }

        val sig = when {
            // Until the microphone listens again.
            st.museCalling && st.museUnclear && st.callPhase != CallPhase.LISTENING -> PerimeterFrameView.SignalMode.UNCLEAR
            st.callPhase == CallPhase.CONNECTING || st.callPhase == CallPhase.WAKING_VM ->
                PerimeterFrameView.SignalMode.CONNECTING
            st.callPhase == CallPhase.LISTENING -> PerimeterFrameView.SignalMode.LISTENING
            st.callPhase == CallPhase.THINKING -> PerimeterFrameView.SignalMode.THINKING
            st.callPhase == CallPhase.SPEAKING -> PerimeterFrameView.SignalMode.SPEAKING
            // Errors are red; amber is kept for the hang-up countdown and yellow for an unclear answer, so they never read alike.
            // Only for a short time when the error appears; the message stays on screen.
            errorFrameOn(st) -> PerimeterFrameView.SignalMode.ERROR
            else -> PerimeterFrameView.SignalMode.OFF
        }
        perimeterView.setSignal(sig, applyLowBrightness)
        perimeterView.setCountdown(if (sig == PerimeterFrameView.SignalMode.LISTENING) st.hangupSeconds else 0)

        val showSuspended = stage == ScreenStage.STANDBY && st.suspendedVmId != null
        val resting = stage == ScreenStage.STANDBY && st.resting && !showSuspended
        // Muse may leave a "sleep" loop for this; the VM cannot make one while it sleeps.
        val sleepClip = if (showSuspended || resting) RoomControls.actionFile("sleep") else null
        setSleepLook(sleepClip != null)
        suspendedPanel.fadeTo(showSuspended)
        // Resting without a sleeping clip: the room stays, dimmed right down.
        restShade.fadeTo(resting, ms = 600L)
        restShade.setBackgroundColor(if (sleepClip != null) 0x59000000 else 0xB3000000.toInt())
        standbyContainer.fadeTo(homeLook && !showSuspended && !resting, rise = 12f)
        if (callShown && !cardShown && talkFlipDue(callFromTalkMs, SystemClock.elapsedRealtime())) {
            // Started from the talk card: the call's card is already in place, so no slide or fade in.
            callFromTalkMs = 0L
            cardShown = true
            fadeTargets[callContainer] = true
            callContainer.animate().cancel()
            callContainer.alpha = 1f
            callContainer.translationY = 0f
            callContainer.visibility = View.VISIBLE
            talkCard.animate().cancel()
            talkCard.visibility = View.GONE
        }
        if (!callShown && callFromTalkMs != 0L && !talkFlipDue(callFromTalkMs, SystemClock.elapsedRealtime())) callFromTalkMs = 0L
        slideCallCard(callShown)
        hangupBtn.fadeTo(stage == ScreenStage.CALL && st.callPhase != CallPhase.IDLE && !st.museCalling && !st.phoneHeld && CallOut.card.value == null, ms = CARD_SLIDE_MS)
        callContainer.fadeTo(callShown, ms = CARD_SLIDE_MS)
        updateCallWidget(callShown && !st.videoCallEnabled)
        setupContainer.fadeTo(stage == ScreenStage.SETUP)

        ensureStillBitmapLoaded(st.avatarAssets)
        // Live H.264 and avatar clips share the hardware decoder, so the room steps aside for live video.
        val liveCall = stage == ScreenStage.CALL && st.videoCallEnabled
        val roomShown = stage != ScreenStage.SETUP && (!showSuspended || sleepClip != null)
        // muse.ai covers everything but the call edge; the room pauses underneath.
        val museShown = musePanel.isOpen && roomShown
        musePanel.fadeTo(museShown, ms = 360L)
        updateMuseMark(st, stage != ScreenStage.SETUP && !museShown && callWidgetShown == null)
        updateMicHint(st)
        // The moment the mic goes off the edge glows red, like the device's own light, then clears.
        if (st.hardwareMicMuted && lastMuted == false && stage != ScreenStage.SETUP) perimeterView.flash(MARK_MUTED)
        lastMuted = st.hardwareMicMuted
        // Settings cover the whole screen; the scene need not decode underneath.
        room.setActive(resumed && roomShown && !liveCall && !museShown && settingsOverlay.visibility != View.VISIBLE)
        room.setCall(callShown)
        // The video call has a round frame of its own.
        room.setFrameHidden(liveCall && callShown)
        // The panorama slides so Muse stands clear of what is on screen: left of the captions
        // in a call, right of a widget on the home screen. RoomControls.brief tells Muse these zones.
        room.setRestShift(when {
            resting -> 0f
            callShown && !st.videoCallEnabled -> -callShiftPx
            (talkLook || ringShown) && !callShown -> -callShiftPx
            widgetShown != null -> if (widgetShown?.right == true) -widgetShiftPx else widgetShiftPx
            // Notices over an empty column: Muse makes room as for a widget.
            noticesUp -> if (chromeRight) -widgetShiftPx else widgetShiftPx
            else -> 0f
        })
        // Muse's voice from sound.speak, outside a call: Muse talks in its room, even from sleep.
        // Muse asking "今いい？" while its call rings talks in its room too.
        val museAsking = st.museCalling && st.callPhase == CallPhase.SPEAKING
        val phase = if (!callShown && (st.museSpeaking || museAsking)) "speak"
            else if (sleepClip != null) "sleep"
            else if (!callShown) "idle" else when (st.callPhase) {
            CallPhase.IDLE -> "idle"
            CallPhase.CONNECTING, CallPhase.WAKING_VM -> "connect"
            CallPhase.LISTENING -> "listen"
            CallPhase.THINKING -> "think"
            CallPhase.SPEAKING -> "speak"
        }
        // Opening the call keeps the loop that is already playing: switching to a listening clip
        // that looks the same restarted Muse from its first frame. The state clips take over once
        // Muse first thinks or speaks.
        if (!callShown) callTurned = false
        else if (phase == "think" || phase == "speak") callTurned = true
        // Stopped from here, it is not a notification's sound: the loop ends as the music fades.
        val musicPlaying = !BluetoothMusic.stopping.value && (BluetoothMusic.state.value.let { it.active && it.playback == "playing" } ||
            SystemClock.elapsedRealtime() - musicStoppedAt < MUSIC_LOOP_GRACE_MS) && !musicHidden()
        val loopPhase = (if (!callTurned && (phase == "connect" || phase == "listen")) "idle" else phase).let {
            when {
                // While the owner's iPhone rings, Muse's own incoming-call loop if it made one.
                it == "idle" && ringShown && st.callFace is CallFace.Ringing && RoomControls.actionFile("incoming") != null -> "incoming"
                // While the phone's music plays on standby, Muse's own music loop if it made one.
                it == "idle" && musicPlaying && musicLoop() != null -> "music"
                else -> it
            }
        }
        if (loopPhase != lastScenePhase) {
            val phase = loopPhase
            lastScenePhase = loopPhase
            room.setStateLoop(if (phase == "idle") null
                else if (phase == "sleep") sleepClip
                else if (phase == "music") musicLoop()
                else RoomControls.actionFile(phase))
        }
        val assets = st.avatarAssets
        room.setLoading(st.errorSeverity == ErrorSeverity.NONE && st.avatarLoading)
        // No room yet: on the home screen with nothing beside it, Muse stands in the middle, and
        // so does the ring while Muse's avatar is still on its way.
        room.setCentred(!room.hasScene && (stage == ScreenStage.STANDBY || stage == ScreenStage.CALL) &&
            !showSuspended && widgetShown == null &&
            st.errorSeverity == ErrorSeverity.NONE && (assets.hasAnyMedia || st.avatarLoading))
        room.setAvatar(loadedStillBitmap, when (st.callPhase) {
            CallPhase.CONNECTING, CallPhase.WAKING_VM -> assets.wakingClip ?: assets.idleClip
            CallPhase.THINKING -> assets.workingClip ?: assets.idleClip
            else -> assets.idleClip
        })

        when (stage) {
            ScreenStage.STANDBY -> if (!showSuspended) renderStandby(st)
            ScreenStage.CALL -> renderCall(st)
            ScreenStage.SETUP -> renderSetup(st)
        }
        if (settingsOverlay.visibility == View.VISIBLE) renderSettings(st) else ownerUnlocked = false
        renderNotices()
        if (musicHold.follow(st.phoneCalls.busy)) rootFrame.postDelayed({ updateWidget(); renderState(MuseRoomsRuntime.state.value) }, MusicHold.SETTLED_MS + 50)
        renderCallCard(st)
        if (resumed) offerNewSetup(st)
    }

    /** Muse's loop for music on standby, saved as "music". */
    private fun musicLoop(): File? = RoomControls.actionFile("music")

    private var offlineSince = 0L
    private val offlineTick = Runnable { renderState(MuseRoomsRuntime.state.value) }

    private fun offlineLong(st: MuseRoomsUiState): Boolean {
        // Any link outage (no Wi-Fi, or Wi-Fi up but Muse out of reach) that has lasted a while.
        // The link loop does not always raise a warning (an unreachable host only drops the link),
        // so the link itself decides; a sleeping VM and a needed re-pair have their own screens.
        val linkDown = st.linkBlocksTalk
        val now = SystemClock.elapsedRealtime()
        if (!linkDown) { offlineSince = 0L; talk.removeCallbacks(offlineTick); return false }
        if (offlineSince == 0L) {
            offlineSince = now
            talk.postDelayed(offlineTick, OFFLINE_WORDS_MS + 50L)
        }
        return now - offlineSince >= OFFLINE_WORDS_MS
    }

    private fun renderStandby(st: MuseRoomsUiState) {
        val muted = st.hardwareMicMuted
        val blocked = muted && st.errorSeverity == ErrorSeverity.NONE
        val hasAvatar = st.errorSeverity == ErrorSeverity.NONE && st.avatarAssets.hasAnyMedia
        // Tapping Muse starts a call, so the pill only appears when something needs attention.
        val outage = offlineLong(st)
        val phoneAway = st.phoneRequired && st.phoneName.isNotEmpty() && !st.phoneConnected
        val notice = when {
            // A call has the whole screen ([renderCallCard]); the pill waits.
            st.callFace != null -> ""
            st.errorSeverity == ErrorSeverity.AUTH_REQUIRED -> st.errorMessage.ifEmpty { getString(R.string.standby_action_repair) }
            // The device sends a pending call end again on its own; no button for that.
            // It reconnects by itself (at once when Wi-Fi returns); the grey mark says it is offline.
            // Words only when Wi-Fi has stayed away a good while.
            outage -> getString(
                if (st.errorMessage == getString(R.string.error_wifi_disconnected)) R.string.standby_no_wifi else R.string.standby_no_link)
            // A link problem makes hasAvatar false; tapping would only reconnect, so say nothing yet.
            st.errorSeverity != ErrorSeverity.NONE -> ""
            // Right after pairing: Muse's avatar is on its way. Both hints step aside for the talk card.
            room.waiting && !talkLook -> getString(R.string.standby_avatar_loading)
            // No room yet: how to get one, in place of the other notices.
            room.centred && !talkLook -> getString(R.string.standby_room_hint)
            phoneAway -> getString(R.string.standby_phone_away)
            WakeWords.state.value.unreadable && !talkLook -> getString(R.string.standby_wake_unreadable)
            !hasAvatar -> getString(R.string.standby_action_tap_to_talk)
            // These two would lie over the talk card's hint; they come back when it goes.
            talkLook -> ""
            // The track playing comes first; a newer version waits behind it.
            else -> nowPlayingNotice().ifEmpty { updateNotice() }
        }
        val musicNotice = notice.isNotEmpty() && notice == nowPlayingNotice()
        val updateShown = notice.isNotEmpty() && notice == updateNotice()
        val wakeShown = notice == getString(R.string.standby_wake_unreadable)
        musicNoticeShown = musicNotice
        // Only a real notice keeps the widgets away; the track name (also while it fades out) and a
        // newer version or an unreadable wake word, which may wait for days, do not.
        // The room hint and the avatar loading line are only hints: the owner can still look around.
        val hintShown = notice == getString(R.string.standby_room_hint) || notice == getString(R.string.standby_avatar_loading)
        realNoticeShown = notice.isNotEmpty() && !musicNotice && !updateShown && !wakeShown && !hintShown
        // Going away, the pill keeps its words and colours while it fades: emptied, it would shrink
        // to a white dot first.
        if (notice.isNotEmpty() && talk.text != notice) {
            talk.text = notice
            talk.setPadding(24, 0, 24, 0)
            val calm = blocked || phoneAway || room.centred || room.waiting || musicNotice || updateShown || wakeShown
            // Deep enough to read on the white empty room as well as on Muse's rooms.
            talk.background = roundedBg(if (calm) 0xA61B2338.toInt() else mint, 26f, if (calm) 0x33FFFFFF else 0, if (calm) 1 else 0)
            talk.setTextColor(if (calm) Color.WHITE else ink)
            if (musicNotice) talk.icon(R.drawable.ic_music_note, 24, Color.WHITE)
            else if (updateShown) talk.icon(R.drawable.ic_update, 24, Color.WHITE)
            else if (!hasAvatar && !room.waiting && st.errorSeverity == ErrorSeverity.NONE && !blocked && !phoneAway) talk.icon(R.drawable.ic_mic, 28, ink)
            else talk.setCompoundDrawables(null, null, null, null)
        }
        placeNotice()
        talk.fadeTo(notice.isNotEmpty(), rise = 8f)
        talk.setOnClickListener {
            when {
                // The track on the notice line: its card comes up, to play from the screen.
                musicNotice -> { bringNowPlaying(); updateWidget() }
                // A newer version: the settings, at the update row (behind the passcode, as always).
                updateShown -> withOwner {
                    ownerUnlocked = true
                    renderSettings(MuseRoomsRuntime.state.value)
                    setSettingsShown(true)
                    settingsSelect?.invoke(settingsDevicePage)
                    settingsScroll?.post { updateRow?.let { settingsScroll?.smoothScrollTo(0, it.top - 120) } }
                }
                // The settings, where the wake word is chosen.
                wakeShown -> withOwner {
                    ownerUnlocked = true
                    renderSettings(MuseRoomsRuntime.state.value)
                    setSettingsShown(true)
                    settingsSelect?.invoke(0)
                }
                st.errorSeverity == ErrorSeverity.AUTH_REQUIRED -> MuseRoomsRuntime.openSetupStep(2)
                outage || st.errorSeverity == ErrorSeverity.NETWORK_WARNING -> MuseRoomsRuntime.reconnectNow()
                // Refused while the device is away; the refusal flashes the edge red.
                phoneAway -> MuseRoomsRuntime.startVoiceCall()
                else -> if (!blocked) MuseRoomsRuntime.startVoiceCall() else flashMicHint()
            }
        }
        talk.setOnLongClickListener(if (st.errorSeverity == ErrorSeverity.NETWORK_WARNING) View.OnLongClickListener {
            startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
            true
        } else null)
        if (micState.tag != muted) {
            micState.tag = muted
            // The Muse mark and the device's red light say it; no words on screen.
            micState.text = ""
            micState.contentDescription = if (muted) getString(R.string.cd_mic_off) else getString(R.string.cd_mic_on)
            micState.setTextColor(0xFFFF949A.toInt())
            micState.setCompoundDrawables(null, null, null, null)
        }
        if (!chromeMoving) layoutChrome(chromeRight)
        // The empty room is white: deep ink from the first frame, not after the next brightness check.
        if (!room.hasScene && chromeLaidOut && !callEngaged) setChromeInk(dark = true)
    }

    private fun renderCall(st: MuseRoomsUiState) {
        // The home screen's hints (how to get a room, tap to talk) are not for a call.
        talk.fadeTo(false, rise = 8f)
        val countdown = st.callPhase == CallPhase.LISTENING && st.hangupSeconds > 0
        callHeaderText.setTextColor(if (countdown) 0xFFFFB648.toInt() else mint)
        callHeaderText.text = when {
            // The edge glow already says listening, thinking or speaking; words only when they help.
            countdown -> getString(R.string.call_phase_countdown, st.hangupSeconds)
            else -> ""
        }
        // TextureView only creates its surface while VISIBLE, so a cover hides it until live video starts.
        val live = st.videoCallEnabled && st.liveVideoActive
        callLiveVideoView.visibility = if (st.videoCallEnabled) View.VISIBLE else View.GONE
        callLiveVideoCover.visibility = if (live) View.GONE else View.VISIBLE
        if (live && st.liveVideoWidth > 0 && st.liveVideoHeight > 0 &&
            (st.liveVideoWidth != lastLiveVideoW || st.liveVideoHeight != lastLiveVideoH)) {
            lastLiveVideoW = st.liveVideoWidth
            lastLiveVideoH = st.liveVideoHeight
            applyAspectFitMatrix(callLiveVideoView, lastLiveVideoW, lastLiveVideoH)
        }
        // In a voice call Muse is the figure in the room; the round frame is only for live video
        // or when there is no avatar to show.
        val inRoom = !st.videoCallEnabled && (room.hasScene ||
            (st.errorSeverity == ErrorSeverity.NONE && st.avatarAssets.hasAnyMedia))
        callBodyFrame.fadeTo(!inRoom)
        val still = !live && loadedStillBitmap != null
        if (still) callAvatarImage.setImageBitmap(loadedStillBitmap)
        callAvatarImage.visibility = if (still) View.VISIBLE else View.GONE
        val visualize = !inRoom && !live && !still
        stageVisualizer.visibility = if (visualize) View.VISIBLE else View.GONE
        if (visualize) stageVisualizer.updateState(st.callPhase, MuseRoomsRuntime.state.value.micRms)
        val transcript = st.transcriptText
        if (transcript.isNotBlank()) lastTalk = transcript
        if (transcript != lastRenderedTranscript) {
            lastRenderedTranscript = transcript
            captionTextView.text = emphasiseLatest(transcript)
            if (!userScrolledUp) captionScrollView.post { glideToLatest() }
        }
    }

    private fun renderSetup(st: MuseRoomsUiState) {
        val step = st.effectiveSetupStep
        setupCloseBtn.visibility = if (st.hasSdkToken && st.isPaired) View.VISIBLE else View.GONE
        if (step > SETUP_STEPS) ensureStillBitmapLoaded(st.avatarAssets)
        val avatar = loadedStillBitmap?.takeIf { step > SETUP_STEPS }
        if (setupAvatarImage.drawable == null || (setupAvatarImage.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap !== avatar) {
            setupAvatarImage.setImageBitmap(avatar)
        }
        setupAvatar.visibility = if (avatar != null) View.VISIBLE else View.GONE
        setupPrimaryBtn.minWidth = if (avatar != null) SETUP_DONE_COLUMN else 0
        for (i in 0 until setupProgress.childCount) {
            setupProgress.getChildAt(i).background = roundedBg(if (i < step) MUSE_BLUE else 0x2BFFFFFF, 3f)
        }
        setupStepHeader.text = when {
            step > SETUP_STEPS -> ""
            setupForUpdate -> getString(R.string.setup_new_header)
            else -> getString(R.string.setup_step_of, step, SETUP_STEPS)
        }
        fun primary(text: String, filled: Boolean = true, action: () -> Unit) = setupPrimaryBtn.apply {
            this.text = text
            background = if (filled) roundedBg(MUSE_BLUE, 28f) else roundedBg(0x12FFFFFF, 28f, 0x2BFFFFFF, 1)
            setTextColor(Color.WHITE)
            setOnClickListener { lastInteractionMs = SystemClock.elapsedRealtime(); action() }
        }
        fun secondary(text: String?, action: () -> Unit = {}) = setupSecondaryBtn.apply {
            visibility = if (text == null) View.GONE else View.VISIBLE
            this.text = text.orEmpty()
            setOnClickListener { lastInteractionMs = SystemClock.elapsedRealtime(); action() }
        }
        when (step) {
            1 -> {
                setupTitle.text = getString(R.string.setup_token_title)
                if (st.hasSdkToken) {
                    setupStatus.text = getString(R.string.setup_token_done, st.sdkTokenMasked)
                    primary(getString(R.string.setup_next)) { MuseRoomsRuntime.openSetupStep(2) }
                    secondary(getString(R.string.setup_token_again)) { showTokenInputDialog() }
                } else {
                    setupStatus.text = getString(R.string.setup_token_lead)
                    primary(getString(R.string.setup_token_enter)) { showTokenInputDialog() }
                    secondary(null)
                }
                setupHelpTitle.text = getString(R.string.setup_token_help_title)
                setupHelp.text = getString(R.string.setup_token_help)
            }
            2 -> {
                setupTitle.text = getString(R.string.setup_pair_title)
                if (st.pairingWindowOpen) {
                    setupStatus.text = getString(R.string.setup_pair_open, st.pairingRemainingSec / 60, st.pairingRemainingSec % 60) +
                        st.pairingStatusText.takeIf { it.isNotBlank() }?.let { "\n$it" }.orEmpty()
                    primary(getString(R.string.setup_pair_stop), filled = false) { MuseRoomsRuntime.stopBlePairing() }
                } else {
                    setupStatus.text = st.pairingStatusText.ifEmpty {
                        getText(if (st.needsPairingRepair) R.string.setup_pair_repair else R.string.setup_pair_lead)
                    }
                    primary(getString(R.string.setup_pair_start)) { MuseRoomsRuntime.startBlePairing(force = st.isPaired) }
                }
                secondary(getString(R.string.setup_back)) {
                    MuseRoomsRuntime.stopBlePairing()
                    MuseRoomsRuntime.openSetupStep(1)
                }
                setupHelpTitle.text = getString(R.string.setup_pair_help_title)
                setupHelp.text = getString(R.string.setup_pair_help, st.bleName)
            }
            3 -> {
                setupTitle.text = getString(R.string.setup_pin_title)
                if (ownerPin.isSet) {
                    setupStatus.text = getString(R.string.setup_pin_done)
                    primary(getString(R.string.setup_next)) { MuseRoomsRuntime.openSetupStep(4) }
                    secondary(getString(R.string.setup_pin_again)) { setNewPin { renderSetup(MuseRoomsRuntime.state.value) } }
                } else {
                    setupStatus.text = getString(R.string.setup_pin_lead)
                    primary(getString(R.string.setup_pin_set)) { setNewPin { MuseRoomsRuntime.openSetupStep(4) } }
                    secondary(getString(R.string.setup_later)) { MuseRoomsRuntime.openSetupStep(4) }
                }
                setupHelpTitle.text = getString(R.string.setup_pin_help_title)
                setupHelp.text = getString(R.string.setup_pin_help)
            }
            else -> {
                setupStepHeader.text = getString(R.string.setup_done_header)
                setupTitle.text = if (setupForUpdate) getString(R.string.setup_done_update_title) else getString(R.string.setup_done_title, st.museName)
                setupStatus.text = getString(R.string.setup_done_lead)
                primary(getString(R.string.setup_done_start)) { finishSetup() }
                secondary(null)
                setupHelpTitle.text = getString(R.string.setup_done_help_title)
                setupHelp.text = getText(R.string.setup_done_help)
            }
        }
    }

    /** Marks a settings button as the chosen one of its row, or not. */
    private fun renderSettings(st: MuseRoomsUiState) {
        renderWakeWord(WakeWords.state.value)
        val selectedChat = st.chats?.selected
        chatButton.text = when (selectedChat) {
            null -> getString(R.string.settings_chat_load_error)
            ChatTargets.MAIN -> dropdown(getString(R.string.chat_main))
            else -> dropdown(selectedChat)
        }
        chatButton.isEnabled = st.isPaired && st.chats != null
        phoneButton.text = dropdown(when {
            st.phoneName.isEmpty() -> getString(R.string.settings_phone_none)
            st.phoneConnected -> getString(R.string.settings_phone_connected, st.phoneName)
            else -> getString(R.string.settings_phone_away, st.phoneName)
        })
        phoneRequiredSwitch.isChecked = st.phoneRequired
        phoneAutoSwitch.isChecked = st.phoneAutoConnect
        recordCallsSwitch.isChecked = st.recordCalls
        sensorLogSwitch.isChecked = Sensors.logging.value
        quickSwitch.isChecked = QuickActions.enabled.value
        renderUpdate()
        phoneAutoSwitch.alpha = if (st.phoneCanReach) 1f else 0.45f
        sensitivityChoice.choose(SENSITIVITIES.indexOf(st.wakeSensitivity))
        modeChoice.choose(if (st.videoCallEnabled) 1 else 0)
        silenceChoice.choose(st.silenceLength)
        val halfScene = io.github.muserooms.service.SceneSize.half.value
        sceneSizeChoice.choose(if (halfScene) 1 else 0)
        val sleepMinutes = if (autoDimEnabled()) autoDimMinutes() else 0
        autoDimChoice.choose((listOf(0) + AUTO_DIM_CHOICES).indexOf(sleepMinutes))
        val pinSet = ownerPin.isSet
        pinStatus.text = getString(if (pinSet) R.string.settings_pin_set else R.string.settings_pin_unset)
        pinStatus.setTextColor(if (pinSet) 0xFFB4C1DF.toInt() else 0xFFFFB4A8.toInt())
        pinButton.text = getString(if (pinSet) R.string.settings_action_change else R.string.settings_action_pin_set)
        pinClearButton.visibility = if (pinSet) View.VISIBLE else View.GONE
        tokenStatus.text = if (st.hasSdkToken) getString(R.string.settings_token_registered) else getString(R.string.settings_token_unregistered)
        pairStatus.text = getString(R.string.settings_pair_status, st.bleName,
            if (st.isPaired) st.linkStatusText else getString(R.string.settings_pair_disconnected))
    }

    private fun stillCacheKey(assets: AvatarAssets): String? {
        val file = assets.stillFile?.takeIf { it.isFile } ?: return null
        return "${assets.ownerKey}|${file.absolutePath}|${assets.revision}|${assets.stillVersion}|${file.lastModified()}|${file.length()}"
    }

    private var stillAssets: AvatarAssets? = null

    private fun ensureStillBitmapLoaded(assets: AvatarAssets) {
        // The same assets object means nothing changed; skip the file checks on every render.
        if (assets === stillAssets) return
        stillAssets = assets
        val key = stillCacheKey(assets)
        if (key == loadedStillKey) return
        loadedStillKey = key
        val path = assets.stillFile?.takeIf { it.isFile }?.absolutePath
        if (path == null) {
            loadedStillBitmap = null
            return
        }
        uiScope.launch {
            val bitmap = withContext(Dispatchers.IO) { Pictures.load(File(path)) }
            // The call card shows it small.
            bitmap?.setHasMipMap(true)
            if (loadedStillKey != key) return@launch
            loadedStillBitmap = bitmap
            renderState(MuseRoomsRuntime.state.value)
        }
    }

    private fun applyAspectFitMatrix(view: TextureView, videoW: Int, videoH: Int) {
        val vw = view.width.toFloat()
        val vh = view.height.toFloat()
        if (vw <= 0f || vh <= 0f || videoW <= 0 || videoH <= 0) return
        val videoAspect = videoW.toFloat() / videoH.toFloat()
        val viewAspect = vw / vh
        val scaleX: Float
        val scaleY: Float
        if (videoAspect > viewAspect) {
            scaleX = 1f
            scaleY = viewAspect / videoAspect
        } else {
            scaleX = videoAspect / viewAspect
            scaleY = 1f
        }
        val m = Matrix()
        m.setScale(scaleX, scaleY, vw / 2f, vh / 2f)
        view.setTransform(m)
    }

    private fun roundedOutline(radiusPx: Float): ViewOutlineProvider = object : ViewOutlineProvider() {
        override fun getOutline(view: View, outline: Outline) {
            outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
        }
    }

    private fun roundedBg(
        fillColor: Int,
        radiusPx: Float,
        strokeColor: Int = 0,
        strokeWidthPx: Int = 0,
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radiusPx
        setColor(fillColor)
        if (strokeWidthPx > 0) setStroke(strokeWidthPx, strokeColor)
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()
}
