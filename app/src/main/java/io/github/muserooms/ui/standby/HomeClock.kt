package io.github.muserooms.ui.standby

import android.animation.ArgbEvaluator
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.graphics.Typeface
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.widget.FrameLayout
import android.widget.TextView
import io.github.muserooms.R
import io.github.muserooms.screen.Box
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.ui.common.label
import io.github.muserooms.ui.common.place
import io.github.muserooms.widget.Widget
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** The date under or beside the time: one size everywhere. */
private const val DATE_SIZE = 22
/** Longer than the clock's fade out (160 ms) when a drag starts. */
private const val DATE_FADE_WAIT_MS = 200L
/** The dark edge under the white clock, and the light one around the deep ink clock. */
private const val SHADOW = 0xCC000000.toInt()
private const val HALO = 0xF2FFFFFF.toInt()
private const val DEEP_INK = 0xFF262A33.toInt()
private val TIME_FMT = DateTimeFormatter.ofPattern("HH:mm")

/** What the clock makes room for on the home screen. */
internal interface ClockHost {
    /** The widget on the card, or null. */
    val widget: SideCard?
    /** The card is on the screen or coming in. */
    val widgetUp: Boolean
    /** The owner drags the scene. */
    val dragging: Boolean
    val talkLook: Boolean
    /** Something else has the clock's place: the talk card, notices or a call. */
    val clockCovered: Boolean
    /** The home screen turned: the widget card goes to this side, as a [full] column or under the clock. */
    fun placeWidget(right: Boolean, full: Boolean)
}

/** The time and the date over the room, with the state of the mic for TalkBack at the other side. */
internal class HomeClock(private val context: Context, private val geo: ScreenGeometry, private val host: ClockHost) {
    // Always the small clock at the top left: there is always a room behind it.
    private val time = context.label("", 60).apply {
        typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        letterSpacing = -0.03f
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        setShadowLayer(8f, 0f, 1f, SHADOW)
    }
    private val date = context.label("", DATE_SIZE).apply {
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        setShadowLayer(8f, 0f, 1f, SHADOW)
    }
    private val mic = context.label("", 17, true).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL }
    private val all = listOf(time, date, mic)

    /** Month, day and weekday, in the order and words of the device's language. */
    private val dateFormat by lazy {
        val locale = context.resources.configuration.locales[0]
        DateTimeFormatter.ofPattern(android.text.format.DateFormat.getBestDateTimePattern(locale, "MMMdEEEE"), locale)
    }

    /** Whether it has been placed once. */
    var laidOut = false
        private set
    /** Which side the clock, date and widget are on, and whether a full-column widget hides the clock. */
    var right = false
        private set
    private var full = false
    /** On its way to the other side: faded out, or fading. */
    private var moving = false
    /** The date sits beside the time while a widget is up (the column is busy), under it otherwise; null before it is placed. */
    private var dateBeside: Boolean? = null
    private val ink = ClockInk()
    private var inkAnim: ValueAnimator? = null
    private val drift = ClockDrift()

    /** Puts the time and the date in [layer], under what is added later. */
    fun addTo(layer: FrameLayout) {
        layer.place(time, 40, 22, 520, 140)
        layer.place(date, 48, 158, 500, 40)
    }

    fun addMicTo(layer: FrameLayout) = layer.place(mic, geo.designW - 360, 82, 320, 40)

    fun setTime(now: LocalDateTime) {
        val timeText = TIME_FMT.format(now)
        val dateText = dateFormat.format(now)
        if (time.text.toString() != timeText) time.text = timeText
        if (date.text.toString() != dateText) date.text = dateText
    }

    fun setMicOff(muted: Boolean) {
        if (mic.tag == muted) return
        mic.tag = muted
        // The Muse mark and the device's red light say it; no words on screen.
        mic.contentDescription = context.getString(if (muted) R.string.cd_mic_off else R.string.cd_mic_on)
    }

    /** Places everything the first time; not while it moves to the other side. */
    fun settle() {
        if (!moving) layOut(right, full)
    }

    /**
     * Lays out the top of the home screen. With [right] the whole of it mirrors: clock, date and
     * widget on the right, so a widget can sit on either side of Muse.
     */
    private fun layOut(right: Boolean, full: Boolean) {
        if (laidOut && this.right == right && this.full == full) return
        laidOut = true
        this.right = right
        this.full = full
        val lead = if (right) Gravity.END else Gravity.START
        val trail = if (right) Gravity.START else Gravity.END
        time.gravity = lead or Gravity.CENTER_VERTICAL
        date.gravity = lead or Gravity.CENTER_VERTICAL
        mic.gravity = trail or Gravity.CENTER_VERTICAL
        time.moveTo(ClockPlace(geo, right).time)
        dateBeside = null
        placeDate(animate = false)
        // At the trailing side, measured from the far edge (600 at 960).
        mic.moveTo(Box(geo.designW - 360, 82, 320, 40).let { if (right) it.mirrored(geo.designW) else it })
        host.placeWidget(right, full)
        applyVisibility()
    }

    private fun View.moveTo(box: Box) {
        layoutParams = (layoutParams as FrameLayout.LayoutParams).apply {
            leftMargin = box.x; topMargin = box.y; width = box.w; height = box.h
        }
    }

    /** The widget card has come or gone: the date goes beside the time, or back under it. */
    fun placeDate(animate: Boolean = true) {
        val beside = host.widgetUp
        if (dateBeside == beside) return
        val moved = dateBeside != null
        dateBeside = beside
        // While the clock is away (a drag, the talk card, a move) the date only changes place, once it
        // has faded out: moved while still fading, it would show at the new place for a moment.
        if (!animate || !moved || host.dragging || moving || host.talkLook || time.alpha < 1f) {
            if (!moved || date.alpha <= 0.01f) putDate(beside, right)
            else {
                val side = right
                date.postDelayed({ if (dateBeside == beside) putDate(beside, side) }, DATE_FADE_WAIT_MS)
            }
            return
        }
        // Time and date go out and come back together: never one before the other.
        val side = right
        val pair = listOf(time, date)
        pair.forEach { it.animate().cancel(); it.animate().alpha(0f).setDuration(140L).setStartDelay(0L).withEndAction(null).start() }
        time.postDelayed({
            putDate(beside, side)
            if (!host.dragging && !host.talkLook) pair.forEach { it.animate().alpha(1f).setDuration(260L).setStartDelay(0L).start() }
        }, 150L)
    }

    private fun putDate(beside: Boolean, right: Boolean) {
        val place = ClockPlace(geo, right)
        if (!beside) {
            date.gravity = (if (right) Gravity.END else Gravity.START) or Gravity.CENTER_VERTICAL
            date.moveTo(place.dateUnderTime)
            return
        }
        // On the time's baseline.
        val cm = time.paint.fontMetrics
        val dm = date.paint.fontMetrics
        val clockBase = 16 + (70 - (cm.descent - cm.ascent)) / 2f - cm.ascent
        // Not the fonts' baselines but a flat-bottomed digit's drawn bottom (round ones dip below the
        // line), so the two sit on one line to the pixel, in any language.
        val dip = time.digitBottom() - date.digitBottom()
        val top = clockBase + dip - ((DATE_H - (dm.descent - dm.ascent)) / 2f - dm.ascent)
        date.gravity = (if (right) Gravity.START else Gravity.END) or Gravity.CENTER_VERTICAL
        date.moveTo(place.dateBesideTime(kotlin.math.round(top).toInt()))
        // Then, once it is laid out there, close whatever is left between the drawn lines. Not sooner: measured
        // from where it was before, it would end up off the line.
        date.addOnLayoutChangeListener(object : View.OnLayoutChangeListener {
            override fun onLayoutChange(v: View, l: Int, t: Int, r: Int, b: Int, oldL: Int, oldT: Int, oldR: Int, oldB: Int) {
                date.removeOnLayoutChangeListener(this)
                date.post { if (dateBeside == true) closeGap(dip) }
            }
        })
    }

    private fun closeGap(dip: Int) {
        val gap = (time.top + time.baseline + dip) - (date.top + date.baseline)
        if (gap == 0) return
        (date.layoutParams as FrameLayout.LayoutParams).topMargin += gap
        date.requestLayout()
    }

    private fun TextView.digitBottom(): Int = Rect().also { paint.getTextBounds("1", 0, 1, it) }.bottom

    /** The clock steps aside for a full widget, for the talk card where Muse stands under it, and for notices. */
    fun applyVisibility() {
        val shown = if (full || host.clockCovered) View.INVISIBLE else View.VISIBLE
        time.visibility = shown
        date.visibility = shown
    }

    /** Moves to the other side with a quick fade out and back in. */
    fun move(right: Boolean, full: Boolean) {
        if (this.right == right && this.full == full) return
        if (moving) return
        moving = true
        // Out where it was, then in where it goes: never a slide across the scene.
        all.forEach { it.animate().cancel(); it.animate().alpha(0f).setDuration(320L).start() }
        time.postDelayed({
            moving = false
            // Read the wish again: a widget may have come or gone during the fade.
            layOut(host.widget?.right ?: right, host.widget?.full ?: full)
            all.forEach { it.animate().alpha(1f).setDuration(480L).start() }
        }, 360L)
    }

    /** The owner drags the scene: out of the way. */
    fun stepAside() = all.forEach { it.animate().cancel(); it.animate().alpha(0f).setDuration(160L).setStartDelay(0L).start() }

    /** Back after a drag or the talk card; a move to the other side brings it back on its own. */
    fun comeBack() {
        if (!moving) all.forEach { it.animate().alpha(1f).setDuration(420L).setStartDelay(0L).start() }
    }

    /** Follows the brightness of the scene [key]; [luma] reads it where the clock stands. */
    fun followScene(key: Long, luma: () -> Float?) =
        setInk(ink.over(key, SystemClock.elapsedRealtime(), System.currentTimeMillis(), luma))

    /** Deep ink ([dark]) or white. */
    fun setInk(dark: Boolean) {
        if (ink.dark == dark) return
        ink.dark = dark
        val from = if (dark) 0f else 1f
        inkAnim?.cancel()
        inkAnim = ValueAnimator.ofFloat(from, 1f - from).apply {
            duration = 900
            interpolator = AccelerateDecelerateInterpolator()
            val eval = ArgbEvaluator()
            addUpdateListener {
                val t = it.animatedValue as Float
                val text = eval.evaluate(t, Color.WHITE, DEEP_INK) as Int
                // A close, strong edge in the opposite colour, so the time reads on any part of a room.
                val halo = eval.evaluate(t, SHADOW, HALO) as Int
                for (v in listOf(time, date)) {
                    v.setTextColor(text)
                    v.setShadowLayer(8f, 0f, 1f * (1f - t), halo)
                }
            }
            start()
        }
    }

    /** Called every second: see [ClockDrift]. [layers] are what the clock stands in, and what moves with it. */
    fun drift(layers: List<View>) {
        val (x, y) = drift.next(System.currentTimeMillis()) ?: return
        // Slowly, never a jump: a sideways step of a few pixels reads as the screen jerking.
        layers.forEach { it.animate().translationX(x).setDuration(2000).setStartDelay(0L).start() }
        date.animate().translationY(y).setDuration(2000).start()
        time.animate().translationY(y).setDuration(2000).start()
    }
}
