package io.github.muserooms.ui.call

import kotlin.math.abs

/** A part of a picture, each side from 0 to 1. */
internal data class FigureBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
}

/** Where a picture lies on the canvas, in its units. */
internal data class PictureBox(val x: Float, val y: Float, val w: Float, val h: Float) {
    fun part(p: FigureBox) = PictureBox(x + p.left * w, y + p.top * h, p.width * w, p.height * h)
}

/** All of a [w]x[h] picture in [box], in its middle; null while a size is unknown. */
internal fun fitIn(box: PictureBox, w: Int, h: Int): PictureBox? {
    if (w <= 0 || h <= 0 || box.w <= 0f || box.h <= 0f) return null
    val scale = minOf(box.w / w, box.h / h)
    return PictureBox(box.x + (box.w - w * scale) / 2f, box.y + (box.h - h * scale) / 2f, w * scale, h * scale)
}

/** Where Muse is in a [w]x[h] picture on a plain ground, by what differs from its corners; null when that cannot be told. */
internal fun findFigure(w: Int, h: Int, pixel: (Int, Int) -> Int): FigureBox? {
    val corners = corners(w, h, pixel)
    val ground = average(corners)
    if (corners.any { it.differs(ground) }) return null
    val columns = IntArray(w)
    val rows = IntArray(h)
    for (y in 0 until h) for (x in 0 until w) if (onWhite(pixel(x, y)).differs(ground)) { columns[x]++; rows[y]++ }
    // One pixel alone is noise.
    val left = columns.indexOfFirst { it > 1 }
    val top = rows.indexOfFirst { it > 1 }
    if (left < 0 || top < 0) return null
    val box = FigureBox(left / w.toFloat(), top / h.toFloat(),
        (columns.indexOfLast { it > 1 } + 1) / w.toFloat(), (rows.indexOfLast { it > 1 } + 1) / h.toFloat())
    return box.takeIf { it.height >= SMALLEST }
}

/**
 * Where a [w]x[h] video goes so that Muse, at [inVideo] of it, is as large as at [target] and stands on the same
 * spot. Null when the two do not look alike, for example with an arm up, or would need too much of a change from [plain].
 */
internal fun matchFigure(w: Int, h: Int, inVideo: FigureBox, target: PictureBox, plain: PictureBox): PictureBox? {
    val shape = inVideo.width * w / (inVideo.height * h)
    val wanted = target.w / target.h
    if (abs(shape / wanted - 1f) > ALIKE) return null
    val scale = target.h / (inVideo.height * h)
    if (scale / (plain.h / h) !in 0.5f..2.5f) return null
    val vw = w * scale
    val vh = h * scale
    return PictureBox(target.x + target.w / 2f - (inVideo.left + inVideo.right) / 2f * vw, target.y + target.h - inVideo.bottom * vh, vw, vh)
}

/**
 * How much brighter each colour of a video must be for its nearly white ground to be as white as the screen around it;
 * null when the ground is no white.
 */
internal fun whitening(w: Int, h: Int, pixel: (Int, Int) -> Int): List<Float>? {
    val ground = average(corners(w, h, pixel))
    if (ground.any { it < NEARLY_WHITE }) return null
    // A little more than needed: the ground is not quite even.
    return ground.map { 255f / (it - UNEVEN) }
}

private fun corners(w: Int, h: Int, pixel: (Int, Int) -> Int) =
    listOf(pixel(0, 0), pixel(w - 1, 0), pixel(0, h - 1), pixel(w - 1, h - 1)).map(::onWhite)

private fun average(colours: List<IntArray>) = IntArray(3) { c -> colours.sumOf { it[c] } / colours.size }

private const val NEARLY_WHITE = 225
private const val UNEVEN = 5
private const val SMALLEST = 0.25f
private const val ALIKE = 0.2f
private const val UNLIKE = 28

private fun onWhite(c: Int): IntArray {
    val a = c ushr 24
    return IntArray(3) { i -> (((c shr (16 - 8 * i)) and 0xFF) * a + 255 * (255 - a)) / 255 }
}

private fun IntArray.differs(other: IntArray) = indices.any { abs(this[it] - other[it]) > UNLIKE }
