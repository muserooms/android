package io.github.muserooms.ui.call

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.SystemClock
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ReplacementSpan
import android.text.style.RelativeSizeSpan
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A picture of the conversation, or the first one of a [video]. It fades in from [since], in uptime ms; null: it is simply there. */
internal class CaptionPicture(val id: String, val picture: Bitmap, val video: Boolean = false, private val since: Long? = null) {
    /** How much of it shows at [now], 0 to 255. */
    fun alpha(now: Long): Int = if (since == null) 255 else ((now - since) * 255 / FADE_MS).coerceIn(0, 255).toInt()

    private companion object { const val FADE_MS = 300L }
}

/** How large a picture stands among the words: one alone in its own shape, several as equal squares beside each other. */
internal object CaptionPictureSize {
    private const val MOST_TALL = 190
    private const val LEAST = 72
    const val GAP = 10

    fun of(w: Int, h: Int, count: Int, room: Int): Pair<Int, Int> {
        if (count > 1) return ((room - GAP * (min(count, IN_A_ROW) - 1)) / min(count, IN_A_ROW)).coerceAtMost(MOST_TALL).let { it to it }
        val scale = min(room / w.toFloat(), MOST_TALL / h.toFloat())
        // A strip stays tall and wide enough for a finger; its middle shows.
        return max((w * scale).roundToInt(), LEAST) to max((h * scale).roundToInt(), LEAST)
    }

    const val IN_A_ROW = 3
}

/**
 * Draws [item] in place of a character, [w] by [h], with round corners. The words' lines stand [spacing] times their height apart;
 * a picture's line must not, so it asks for that much less.
 */
internal class CaptionPictureSpan(val item: CaptionPicture, val w: Int, private val h: Int, private val spacing: Float) : ReplacementSpan() {
    private val round = Path().apply { addRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), RADIUS, RADIUS, Path.Direction.CW) }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        val p = item.picture
        val scale = max(w / p.width.toFloat(), h / p.height.toFloat())
        shader = BitmapShader(p, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply { setScale(scale, scale); postTranslate((w - p.width * scale) / 2, (h - p.height * scale) / 2) })
        }
    }
    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?): Int {
        fm?.apply { ascent = -(h / spacing).roundToInt(); top = ascent; descent = 0; bottom = 0 }
        return w
    }

    override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) {
        canvas.save()
        canvas.translate(x, top.toFloat())
        val alpha = item.alpha(SystemClock.uptimeMillis())
        if (alpha < 255) canvas.saveLayerAlpha(0f, 0f, w.toFloat(), h.toFloat(), alpha)
        canvas.drawPath(round, this.paint)
        if (item.video) drawPlay(canvas)
        if (alpha < 255) canvas.restore()
        canvas.restore()
    }

    private fun drawPlay(canvas: Canvas) {
        val sign = Paint(Paint.ANTI_ALIAS_FLAG)
        val cx = w / 2f
        val cy = h / 2f
        canvas.drawCircle(cx, cy, PLAY, sign.apply { color = 0x99101218.toInt() })
        val r = PLAY * 0.45f
        canvas.drawPath(Path().apply { moveTo(cx - r * 0.7f, cy - r); lineTo(cx + r * 1.1f, cy); lineTo(cx - r * 0.7f, cy + r); close() }, sign.apply { color = -1 })
    }

    private companion object { const val RADIUS = 14f; const val PLAY = 26f }
}

/** A paragraph of [items], in rows; [room] is how wide the words are, [spacing] how far their lines stand apart. */
internal fun SpannableStringBuilder.addPictures(items: List<CaptionPicture>, room: Int, spacing: Float) {
    items.forEachIndexed { i, item ->
        if (i > 0) {
            val gap = length
            if (i % CaptionPictureSize.IN_A_ROW == 0) append("\n") else append(" ")
            setSpan(GapSpan(CaptionPictureSize.GAP), gap, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        val (w, h) = CaptionPictureSize.of(item.picture.width, item.picture.height, items.size, room)
        val at = length
        append(PICTURE)
        setSpan(CaptionPictureSpan(item, w, h, spacing), at, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
}

/** The last line of a text gets no room under it, which a picture there would lack. */
internal fun SpannableStringBuilder.endAfterPicture() {
    if (lastOrNull() != PICTURE[0]) return
    val at = length
    append("\n\u200B")
    setSpan(RelativeSizeSpan(0.1f), at, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
}

private const val PICTURE = "\uFFFC"

private class GapSpan(private val wide: Int) : ReplacementSpan() {
    override fun getSize(paint: Paint, text: CharSequence, start: Int, end: Int, fm: Paint.FontMetricsInt?) = wide
    override fun draw(canvas: Canvas, text: CharSequence, start: Int, end: Int, x: Float, top: Int, y: Int, bottom: Int, paint: Paint) = Unit
}
