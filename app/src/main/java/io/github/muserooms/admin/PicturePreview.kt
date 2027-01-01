package io.github.muserooms.admin

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import io.github.muserooms.files.VmFiles
import io.github.muserooms.state.ChatMedia
import io.github.muserooms.state.picturesLine
import io.github.muserooms.talk.pictures.ChatPictures

/** Drawn hills at three times of the day, which come into the conversation the way Muse's pictures do. */
internal object PicturePreview {
    private class Day(val sky: Long, val horizon: Long, val sun: Long, val hills: Long)
    private val days = listOf(
        Day(0xFF7FC4F2, 0xFFE3F4FD, 0xFFFFF6D6, 0xFF5E9E6B),
        Day(0xFFE9795D, 0xFFFBD08A, 0xFFFFF0C2, 0xFF7A4B63),
        Day(0xFF1B2450, 0xFF6C5C9C, 0xFFF4F0DA, 0xFF232B45),
    )
    private val media = days.indices.map { ChatMedia("sample-$it", ChatMedia.Kind.IMAGE, "$it") }

    /** What the captions say where the pictures stand. */
    val line get() = picturesLine(media)

    suspend fun send(pictures: ChatPictures) {
        pictures.clear()
        pictures.expect(media)
        pictures.fetch(media, VmFiles.Vm { path, _, _, out -> draw(days[path.toInt()]).compress(Bitmap.CompressFormat.PNG, 100, out); 0L })
    }

    private fun draw(day: Day): Bitmap = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888).also { b ->
        val c = Canvas(b)
        c.drawPaint(Paint().apply { shader = LinearGradient(0f, 0f, 0f, H * 0.8f, day.sky.toInt(), day.horizon.toInt(), Shader.TileMode.CLAMP) })
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawCircle(W * 0.7f, H * 0.32f, H * 0.1f, p.apply { color = day.sun.toInt() })
        p.color = day.hills.toInt()
        for ((x, alpha) in listOf(0.15f to 110, 0.85f to 170, 0.45f to 255)) {
            p.alpha = alpha
            c.drawOval(W * (x - 0.6f), H * 0.62f, W * (x + 0.6f), H * 1.6f, p)
        }
    }

    private const val W = 1200
    private const val H = 800
}
