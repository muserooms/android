package io.github.muserooms.room

import android.graphics.Bitmap
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import io.github.muserooms.muse.protocol.CommandFailure
import java.io.File
import kotlin.math.abs

/** What is in a picture or a video, as this device reads it. */
internal interface SceneMedia {
    /** The size of the picture in [file]; throws what Muse is told when it is none, or too large. */
    fun picture(file: File): Pair<Int, Int>
    /** Throws what Muse is told when it cannot be read. */
    fun clip(file: File): Clip
    /** How long the video runs, or 0 when it cannot be read. */
    fun lengthMs(file: File): Long
}

/** A video: [frames] are small ones of its course, each as its pixels. [plays]: this device has a decoder for it. */
internal class Clip(val width: Int?, val height: Int?, val frames: List<IntArray>, val plays: Boolean = true)

internal object ClipCheck {
    /** Two frames that differ by less, of 255, show the same picture. */
    private const val STILL_DIFF = 0.4

    fun size(clip: Clip): Pair<Int, Int> {
        if (clip.width == null || clip.height == null) throw CommandFailure("not_video", "The file has no playable video track")
        return clip.width to clip.height
    }

    /** Refuses what would show nothing here, such as 10-bit colour: it would take the place of a clip that plays. */
    fun plays(clip: Clip) {
        if (!clip.plays) throw CommandFailure("not_playable",
            "The Echo Show cannot play this video's format. Encode it as H.264 with 8-bit 4:2:0 colour (ffmpeg: -c:v libx264 -pix_fmt yuv420p)")
    }

    /** Refuses a still picture saved as a video: it looks frozen on the screen. */
    fun moves(clip: Clip) {
        val most = clip.frames.zipWithNext { a, b -> meanLumaDiff(a, b) }.maxOrNull()
        if (most != null && most < STILL_DIFF) throw CommandFailure("still",
            "This video does not move: it is a still picture. Make a clip where you really move (see scene.brief)")
    }

    /** Average brightness difference of two same-size frames, 0-255. */
    fun meanLumaDiff(a: IntArray, b: IntArray): Double {
        if (a.isEmpty() || a.size != b.size) return 255.0
        var sum = 0L
        for (i in a.indices) {
            fun luma(c: Int) = (((c shr 16) and 0xFF) * 77 + ((c shr 8) and 0xFF) * 150 + (c and 0xFF) * 29) shr 8
            sum += abs(luma(a[i]) - luma(b[i]))
        }
        return sum.toDouble() / a.size
    }
}

internal object DeviceMedia : SceneMedia {
    /** A shorter clip is not looked at for movement. */
    private const val SHORT_MS = 500L

    override fun picture(file: File) = Pictures.check(file)

    override fun clip(file: File): Clip = try {
        reading(file) { r ->
            val frames = frames(r)
            Clip(r.number(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toInt(), r.number(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toInt(),
                frames, plays = frames.isNotEmpty() || hasDecoder(file))
        }
    } catch (_: Exception) {
        throw CommandFailure("not_video", "Could not read the video")
    }

    override fun lengthMs(file: File): Long =
        runCatching { reading(file) { it.number(MediaMetadataRetriever.METADATA_KEY_DURATION) } }.getOrNull() ?: 0L

    /** Asked only where no frame could be read, which can also be for want of memory. */
    private fun hasDecoder(file: File): Boolean {
        val tracks = MediaExtractor()
        return try {
            tracks.setDataSource(file.absolutePath)
            val video = (0 until tracks.trackCount).map(tracks::getTrackFormat).firstOrNull { it.getString(MediaFormat.KEY_MIME)?.startsWith("video/") == true }
            video == null || MediaCodecList(MediaCodecList.REGULAR_CODECS).findDecoderForFormat(video) != null
        } catch (_: Exception) {
            true
        } finally { tracks.release() }
    }

    /** From a fifth, half and four fifths of the way through. */
    private fun frames(r: MediaMetadataRetriever): List<IntArray> {
        val ms = r.number(MediaMetadataRetriever.METADATA_KEY_DURATION) ?: return emptyList()
        if (ms < SHORT_MS) return emptyList()
        return listOf(0.2, 0.5, 0.8).mapNotNull { at ->
            r.getScaledFrameAtTime((ms * 1000 * at).toLong(), MediaMetadataRetriever.OPTION_CLOSEST, 96, 32)?.let(::pixels)
        }
    }

    private fun pixels(b: Bitmap) = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height); b.recycle() }

    private fun MediaMetadataRetriever.number(key: Int): Long? = extractMetadata(key)?.toLongOrNull()

    private fun <T> reading(file: File, use: (MediaMetadataRetriever) -> T): T {
        val r = MediaMetadataRetriever()
        return try { r.setDataSource(file.absolutePath); use(r) } finally { r.release() }
    }
}
