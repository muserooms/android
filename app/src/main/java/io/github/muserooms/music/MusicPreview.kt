package io.github.muserooms.music

import android.graphics.Bitmap
import io.github.muserooms.admin.PreviewSamples

/** The made-up track of the now-playing card's adb UI preview. */
internal object MusicPreview {
    fun state(samples: PreviewSamples, now: Long) = BluetoothMusicState(
        session = true, phoneConnected = true, device = "iPhone", playback = "playing",
        title = samples.songs[2], artist = samples.artist, album = "Preview",
        durationMs = 225_000L, positionMs = 83_000L, positionAt = now, hasArt = true,
        playingSeenAt = now,
        queue = samples.songs.mapIndexed { i, t -> QueueEntry(title = t, artist = samples.artist, queueId = i.toLong()) },
        queueTitle = "Preview", activeQueueId = 2L,
    )

    /** A plain gradient square standing in for cover art in the preview. */
    fun art(): Bitmap = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888).also { bmp ->
        val canvas = android.graphics.Canvas(bmp)
        val paint = android.graphics.Paint().apply {
            shader = android.graphics.LinearGradient(0f, 0f, 300f, 300f, 0xFFFFB36B.toInt(), 0xFF6B4BFF.toInt(),
                android.graphics.Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, 300f, 300f, paint)
    }
}
