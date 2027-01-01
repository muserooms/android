package io.github.muserooms.ui.call

import android.animation.Animator
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.ImageView
import io.github.muserooms.R

/** Who calls, in a circle on the [CallCard]: the photo, the initials or a figure, or Muse. Two soft rings spread out from it while it rings. */
internal class CallFace(private val context: Context, private val museMark: Bitmap) {
    private val pulses = List(2) { View(context).apply { background = circle(); alpha = 0f } }
    private val icon = ImageView(context).apply {
        background = circle()
        scaleType = ImageView.ScaleType.FIT_CENTER
        clipToOutline = true  // a photo is round too
    }
    private var rings = false

    /** To be put in the same place, [SIZE] wide and high, the lowest first. */
    val views: List<View> = pulses + icon

    /** Muse as its avatar, whole, else its mark; or the person: the [photo], else the initials, else a figure. [moving]: it may ring at once. */
    fun show(look: CallLook, photo: Bitmap?, moving: Boolean) {
        val muse = look.icon == CallLook.Icon.MUSE
        rings = muse || look.icon == CallLook.Icon.RINGING
        views.forEach { v ->
            (v.background as GradientDrawable).apply { if (muse) setColor(BLUE) else colors = intArrayOf(PERSON_TOP, PERSON_BOTTOM) }
        }
        val mark = muse && photo == null
        val initials = Initials.of(look.name)
        when {
            mark -> icon.setImageBitmap(museMark)
            photo != null -> icon.setImageBitmap(photo)
            initials.isNotEmpty() -> icon.setImageBitmap(letters(initials))
            else -> icon.setImageResource(R.drawable.ic_person)
        }
        icon.scaleType = if (mark) ImageView.ScaleType.FIT_CENTER else ImageView.ScaleType.CENTER_CROP
        val inset = if (mark) SIZE / 4 else 0
        icon.setPadding(inset, inset, inset, inset)
        pulse(moving && rings)
    }

    /** It springs up, and rings if it is a call coming in. */
    fun arrive(delayMs: Long) {
        icon.scaleX = 0.6f; icon.scaleY = 0.6f
        icon.animate().scaleX(1f).scaleY(1f).setDuration(520L).setStartDelay(delayMs).setInterpolator(OvershootInterpolator(2f)).start()
        pulse(rings)
    }

    /** At its own size at once. */
    fun settle() { icon.scaleX = 1f; icon.scaleY = 1f }

    fun rest() = pulse(false)

    private fun letters(text: String): Bitmap = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888).also { bitmap ->
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = if (text.length > 1) 42f else 50f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        // Centred on what is drawn, as the letters differ in height.
        val drawn = Rect().also { paint.getTextBounds(text, 0, text.length, it) }
        Canvas(bitmap).drawText(text, SIZE / 2f, SIZE / 2f - drawn.exactCenterY(), paint)
    }

    private fun pulse(on: Boolean) = pulses.forEachIndexed { i, v ->
        (v.tag as? Animator)?.cancel()
        v.tag = null
        v.alpha = 0f
        if (!on) return@forEachIndexed
        v.tag = ObjectAnimator.ofPropertyValuesHolder(v,
            PropertyValuesHolder.ofFloat(View.SCALE_X, 1f, PULSE_SCALE),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, 1f, PULSE_SCALE),
            PropertyValuesHolder.ofFloat(View.ALPHA, 0.45f, 0f)).apply {
            duration = PULSE_MS
            startDelay = i * PULSE_MS / 2
            repeatCount = ValueAnimator.INFINITE
            interpolator = DecelerateInterpolator(1.4f)
            start()
        }
    }

    private fun circle() = GradientDrawable().apply { shape = GradientDrawable.OVAL }

    companion object {
        const val SIZE = 104
        private val BLUE = 0xFF1A6EF0.toInt()
        private val PERSON_TOP = 0xFFA6AEC2.toInt()
        private val PERSON_BOTTOM = 0xFF747D94.toInt()
        private const val PULSE_MS = 2_000L
        /** As far as the card's top edge. */
        private const val PULSE_SCALE = 1.75f
    }
}
