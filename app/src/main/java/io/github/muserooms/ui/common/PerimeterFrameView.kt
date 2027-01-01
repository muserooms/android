package io.github.muserooms.ui.common

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RectF
import android.os.SystemClock
import android.util.TypedValue
import android.view.View
import kotlin.math.PI
import kotlin.math.sin

/** The hang-up countdown's amber: deeper than the listening glow so it reads as a warning. */
private const val COUNTDOWN_RGB = 0xFFA51A

/** An answer that says neither yes nor no: a clear yellow, apart from the amber of the countdown and the red of an error. */
private const val UNCLEAR_RGB = 0xFFDD00

/**
 * The call signal around the screen: a soft glow that is brightest at the outer edge and
 * fades towards the inside. It fades in and out, and crossfades between signal colours.
 */
class PerimeterFrameView(context: android.content.Context) : View(context) {
    enum class SignalMode {
        OFF,
        CONNECTING,
        LISTENING,
        THINKING,
        SPEAKING,
        ERROR,
        /** The owner's answer said neither yes nor no. */
        UNCLEAR,
        /** A conversation did not open or broke off: a card says why, over a darkened room. */
        FAILED,
    }

    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val sweepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val sweepShader by lazy {
        android.graphics.LinearGradient(0f, 0f, 0f, depthPx, 0xFFC4B5FD.toInt(), 0x00C4B5FD,
            android.graphics.Shader.TileMode.CLAMP)
    }
    // One pending redraw at a time: each outside invalidate() used to start another chain.
    private val frameTick = Runnable { invalidate() }
    private fun nextFrame(ms: Long) { removeCallbacks(frameTick); postDelayed(frameTick, ms) }
    private val rect = RectF()
    private val ring = Path()
    private val segment = Path()
    private val measure = PathMeasure()
    private val depthPx = dp(22f)
    private val rings = 18
    private var mode: SignalMode = SignalMode.OFF
    private var dimFactor = 1f
    /** The room is dark behind a card; it brightens again with the light going out. */
    private var darkens = false

    /** The voice now heard, 0..1: the owner's while listening, Muse's while speaking. */
    var voiceLevel: (SignalMode) -> Float = { 0f }
    private var voice = 0f
    private var countdownEnd = 0L
    private var phaseStartMs = SystemClock.uptimeMillis()

    // Fade state: level goes 0..1; colour blends from the previous signal to the current one.
    private var level = 0f
    private var levelFrom = 0f
    private var levelTarget = 0f
    private var levelStartMs = 0L
    private var colorFrom = 0
    private var colorTo = 0
    private var colorStartMs = 0L

    private var flashRgb = 0
    private var flashStart = 0L

    /** A short glow in [rgb] round the edge on top of any signal: in quickly, held, then gone. */
    fun flash(rgb: Int) {
        flashRgb = rgb and 0x00FFFFFF
        flashStart = SystemClock.uptimeMillis()
        invalidate()
    }

    /** 0..1 for the flash now: 150 ms in, held to 900 ms, faded out by FLASH_MS. */
    private fun flashLevel(): Float {
        if (flashStart == 0L) return 0f
        val t = SystemClock.uptimeMillis() - flashStart
        return when {
            t < 150L -> t / 150f
            t < 900L -> 1f
            t < FLASH_MS -> 1f - ((t - 900L) / (FLASH_MS - 900f))
            else -> { flashStart = 0L; 0f }
        }
    }

    private fun drawFlash(canvas: Canvas, f: Float) {
        val reach = depthPx * 1.6f
        val step = reach / rings
        ringPaint.strokeWidth = step + 1f
        for (i in 0 until rings) {
            val inset = step * i + step / 2f
            val u = (i + 0.5f) / rings
            val falloff = 0.8f * (1f - u).let { it * it * it }
            rect.set(inset, inset, width - inset, height - inset)
            ringPaint.color = flashRgb or ((255 * falloff * f).toInt().coerceIn(0, 255) shl 24)
            canvas.drawRect(rect, ringPaint)
        }
        nextFrame(33L)
    }

    fun setCountdown(seconds: Int) {
        if (seconds == 0 && countdownEnd == 0L) return
        if (seconds > 0 && countdownEnd != 0L) return
        countdownEnd = if (seconds == 0) 0L else SystemClock.uptimeMillis() + seconds * 1000L
        invalidate()
    }

    fun setSignal(newMode: SignalMode, nightDim: Boolean) {
        val dim = if (nightDim) 0.55f else 1f
        if (mode == newMode && dimFactor == dim) return
        val now = SystemClock.uptimeMillis()
        if (mode != newMode) {
            pulseFrom = currentPulse(now)
            colorFrom = currentColor(now)
            if (newMode != SignalMode.OFF) {
                colorTo = colorOf(newMode)
                darkens = newMode == SignalMode.FAILED
            }
            if (mode == SignalMode.OFF) colorFrom = colorTo
            colorStartMs = now
            levelFrom = currentLevel(now)
            levelTarget = if (newMode == SignalMode.OFF) 0f else 1f
            levelStartMs = now
            phaseStartMs = now
        }
        mode = newMode
        dimFactor = dim
        invalidate()
    }

    private fun colorOf(m: SignalMode) = when (m) {
        SignalMode.OFF -> colorTo
        SignalMode.CONNECTING -> 0xFF38BDF8.toInt()
        SignalMode.LISTENING -> 0xFF00D4FF.toInt()
        SignalMode.THINKING -> 0xFFA78BFA.toInt()
        SignalMode.SPEAKING -> 0xFF34D399.toInt()
        SignalMode.ERROR -> 0xFFEF4444.toInt()
        SignalMode.UNCLEAR, SignalMode.FAILED -> UNCLEAR_RGB or (0xFF shl 24)
    }

    private fun currentLevel(now: Long): Float {
        val dur = if (levelTarget > levelFrom) FRAME_IN_MS else FRAME_OUT_MS
        val t = ((now - levelStartMs) / dur).coerceIn(0f, 1f)
        val e = t * t * (3 - 2 * t)
        level = levelFrom + (levelTarget - levelFrom) * e
        return level
    }

    private fun blend(now: Long): Float {
        val t = ((now - colorStartMs) / COLOR_FADE_MS).coerceIn(0f, 1f)
        return t * t * (3 - 2 * t)
    }

    private fun currentColor(now: Long): Int {
        val t = blend(now)
        fun mix(shift: Int): Int {
            val from = (colorFrom shr shift) and 0xFF
            val to = (colorTo shr shift) and 0xFF
            return (from * (1 - t) + to * t).toInt()
        }
        return (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = SystemClock.uptimeMillis()
        val lv = currentLevel(now)
        val fading = lv != levelTarget || now - colorStartMs < COLOR_FADE_MS
        val flashing = flashLevel()
        if (darkens) canvas.drawColor((255 * MuseCard.DIM * lv).toInt() shl 24)
        if (flashing > 0f) drawFlash(canvas, flashing)
        if (lv <= 0.001f) return
        val t = (now - phaseStartMs) / 1000.0
        val strength = currentPulse(now) * dimFactor * lv
        val rgb = currentColor(now) and 0x00FFFFFF
        val countdown = countdownEnd != 0L && mode == SignalMode.LISTENING
        val fraction = if (countdown) ((countdownEnd - SystemClock.uptimeMillis()) / 5000f).coerceIn(0f, 1f) else 1f
        val voiced = !countdown && (mode == SignalMode.LISTENING || mode == SignalMode.SPEAKING)
        if (voiced) {
            val heard = voiceLevel(mode).coerceIn(0f, 1f)
            // Rise quickly with a word, ease back between them.
            voice = if (heard > voice) voice * 0.45f + heard * 0.55f else voice * 0.86f + heard * 0.14f
        } else {
            voice = 0f
        }
        val voiceGain = 1.1f + 0.7f * voice
        // The frame slides in from the screen's edges as it comes and back out as it goes.
        val reach = depthPx * lv * (if (voiced) 1.4f + 1.2f * voice else 1f)
        val step = reach / rings
        ringPaint.strokeWidth = step + 1f
        for (i in 0 until rings) {
            val inset = step * i + step / 2f
            // One smooth gradient from the outer edge, thinning quickly inward; no hard line.
            val u = (i + 0.5f) / rings
            val falloff = 0.62f * (1f - u).let { it * it * it }
            rect.set(inset, inset, width - inset, height - inset)
            ring.rewind()
            ring.addRect(rect, Path.Direction.CW)
            if (countdown) {
                // The used part of the countdown stays as a faint warm trace; the rest is a deep amber,
                // strong enough to read over a bright room.
                ringPaint.color = COUNTDOWN_RGB or ((60 * falloff * lv).toInt() shl 24)
                canvas.drawPath(ring, ringPaint)
                measure.setPath(ring, true)
                segment.rewind()
                measure.getSegment(0f, measure.length * fraction, segment, true)
                ringPaint.color = COUNTDOWN_RGB or ((430 * falloff * lv).toInt().coerceAtMost(255) shl 24)
                canvas.drawPath(segment, ringPaint)
            } else {
                // The signal keeps its own colour (whose turn it is); the voice only swells it.
                val gain = if (voiced) voiceGain else 1f
                ringPaint.color = rgb or ((255 * falloff * strength * gain).toInt().coerceIn(0, 255) shl 24)
                canvas.drawPath(ring, ringPaint)
            }
        }
        if (mode == SignalMode.THINKING && !countdown) {
            val cycle = ((t % 1.2) / 1.2).toFloat()
            val pos = if (cycle < 0.5f) cycle * 2f else (1f - cycle) * 2f
            val bandW = width * 0.28f
            val left = pos * (width - bandW)
            sweepPaint.shader = sweepShader
            sweepPaint.alpha = (230 * dimFactor * lv).toInt().coerceIn(0, 255)
            canvas.drawRect(left, 0f, left + bandW, reach, sweepPaint)
        }
        val animating = fading || countdown && fraction > 0f ||
            mode == SignalMode.CONNECTING || mode == SignalMode.THINKING || voiced
        if (animating) nextFrame(33L)
    }

    private var pulseFrom = 0.9f

    /** A slow, gentle breathing per signal, blended from the previous one after a change. */
    private fun currentPulse(now: Long): Float {
        val t = (now - phaseStartMs) / 1000.0
        val p = when (mode) {
            SignalMode.CONNECTING -> (0.55 + 0.45 * (0.5 + 0.5 * sin(t * 2 * PI / 1.8))).toFloat()
            SignalMode.SPEAKING -> (0.7 + 0.3 * (0.5 + 0.5 * sin(t * 2 * PI / 1.2))).toFloat()
            SignalMode.THINKING -> 0.65f
            else -> 0.9f
        }
        val b = blend(now)
        return pulseFrom + (p - pulseFrom) * b
    }

    private companion object {
        const val COLOR_FADE_MS = 700f
        const val FRAME_IN_MS = 600f
        const val FRAME_OUT_MS = 700f
        const val FLASH_MS = 1600L
    }

    private fun dp(v: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)
}
