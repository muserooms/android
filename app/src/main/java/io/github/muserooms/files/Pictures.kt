package io.github.muserooms.files

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.screen.ScreenGeometry
import java.io.File

/**
 * Pictures from outside, by their pixels: a small file can hold a picture that fills the memory, and Android
 * stops an app that draws one over 100 MB. A saved picture would do that again at every start.
 */
internal object Pictures {
    /** More than this is not taken: some formats need all of it in memory even to be made smaller. */
    private const val MAX_PIXELS = 40_000_000L
    /** The longest side a graphics chip surely draws. */
    private const val MAX_SIDE = 4096

    /** The size of the picture in [file]; throws what Muse is told when it is none, or too large. */
    fun check(file: File): Pair<Int, Int> {
        val o = bounds(file)
        if (o.outWidth <= 0 || o.outHeight <= 0) throw CommandFailure("not_image", "Could not decode the picture")
        if (tooLarge(o.outWidth, o.outHeight)) {
            throw CommandFailure("too_large", "This is ${o.outWidth}x${o.outHeight}, too many pixels for this device. Make it smaller and send it again")
        }
        return o.outWidth to o.outHeight
    }

    /** The picture, no finer than the screen can use; null when it cannot be shown. Not for the main thread. */
    fun load(file: File, budget: Long = screenBudget(ScreenGeometry.current)): Bitmap? = try {
        val o = bounds(file)
        if (o.outWidth <= 0 || o.outHeight <= 0 || tooLarge(o.outWidth, o.outHeight)) null
        else BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample(o.outWidth, o.outHeight, budget) })
    } catch (_: Exception) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }

    fun tooLarge(w: Int, h: Int): Boolean = w.toLong() * h > MAX_PIXELS

    /** Twice the scene's width and height: a picture made for a finer screen stays as it is. */
    fun screenBudget(geo: ScreenGeometry): Long = 4L * geo.sceneW * geo.sceneH

    /** By how much to divide each side (a power of two, as the decoder wants) to stay within [budget] pixels. */
    fun sample(w: Int, h: Int, budget: Long): Int {
        var by = 1
        while ((w / by).toLong() * (h / by) > budget || maxOf(w, h) / by > MAX_SIDE) by *= 2
        return by
    }

    private fun bounds(file: File) = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
        BitmapFactory.decodeFile(file.path, this)
    }
}
