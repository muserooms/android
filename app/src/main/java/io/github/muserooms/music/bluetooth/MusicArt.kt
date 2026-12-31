package io.github.muserooms.music.bluetooth

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadata
import android.net.Uri
import android.util.Log

/**
 * Follows a track's cover art: a bitmap from the metadata, else a URI that [load] reads off the main thread. [load]
 * gives it back on the main thread, where everything here runs, or null when it cannot be read.
 */
internal class MusicArt(
    private val load: (uri: String, done: (Bitmap?) -> Unit) -> Unit,
    private val show: (Bitmap?) -> Unit,
) {
    /** The art now shown or being loaded: a bitmap from the metadata, or the URI it is read from. */
    private var key: Any? = null
    /** The URI that could not be read last, and how often. */
    private var failed: Pair<String, Int>? = null

    fun follow(track: MusicTrack?) {
        val bitmap = track?.picture(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: track?.picture(MediaMetadata.METADATA_KEY_ART)
            ?: track?.picture(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            ?: track?.icon
        if (bitmap != null) {
            if (key !== bitmap) { key = bitmap; show(bitmap) }
            return
        }
        val uri = track?.words(
            MediaMetadata.METADATA_KEY_ALBUM_ART_URI, MediaMetadata.METADATA_KEY_ART_URI, MediaMetadata.METADATA_KEY_DISPLAY_ICON_URI,
        ) ?: track?.iconUri?.takeIf { it.isNotBlank() }
        if (uri == null) {
            if (key != null) { key = null; show(null) }
            return
        }
        if (uri == key) return
        key = uri
        show(null)
        // Another track may have come meanwhile.
        load(uri) { decoded ->
            if (key != uri) return@load
            if (decoded != null) return@load show(decoded)
            // The phone may still be sending it: read again when it next says something, a few times.
            val times = (failed?.takeIf { it.first == uri }?.second ?: 0) + 1
            failed = uri to times
            if (times < MOST_TRIES) key = null
        }
    }

    /** The next track's art is read again, also when it is the same. */
    fun forget() { key = null }

    companion object {
        const val MOST_TRIES = 3
        private const val TAG = "MuseRoomsBtMusic"
        /** Cover art is decoded down to about this size: the card shows it at well under 200 px. */
        private const val ART_PX = 400

        /** By how much to shrink a picture of this size, as a power of two: no side gets smaller than [ART_PX]. */
        fun shrinkBy(width: Int, height: Int): Int {
            var sample = 1
            while (width / (sample * 2) >= ART_PX && height / (sample * 2) >= ART_PX) sample *= 2
            return sample
        }

        fun decode(ctx: Context, uri: String): Bitmap? = try {
            val u = Uri.parse(uri)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            val sample = shrinkBy(bounds.outWidth, bounds.outHeight)
            ctx.contentResolver.openInputStream(u)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
            }
        } catch (e: Exception) {
            Log.w(TAG, "cannot read the cover art: ${e.javaClass.simpleName}")
            null
        }
    }
}
