package io.github.muserooms.ui.call

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.os.SystemClock
import io.github.muserooms.files.Pictures
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.state.ChatMedia
import io.github.muserooms.talk.pictures.ChatPictures
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The pictures of the conversation as its captions draw them: no larger than they stand there. */
internal class CaptionPictures(
    private val pictures: ChatPictures,
    geo: ScreenGeometry,
    private val read: suspend (ChatMedia, File) -> Bitmap? = { media, file -> withContext(Dispatchers.IO) { small(media, file, geo) } },
    private val now: () -> Long = SystemClock::uptimeMillis,
) {
    private val drawn = HashMap<String, Bitmap>()
    private val failed = HashSet<String>()
    /** When each was given out first. */
    private val since = HashMap<String, Long>()

    /** Those of [ids] in their order, one that cannot be had left out. None while one is on its way: their sizes depend on each other. */
    fun of(ids: List<String>): List<CaptionPicture> {
        val files = pictures.files.value
        val media = ids.mapNotNull { id -> pictures.full.look.value.all.find { it.id == id } }
        if (media.any { it.id !in drawn && it.id !in failed && !(it.id in files && files[it.id] == null) }) return emptyList()
        return media.mapNotNull { m ->
            drawn[m.id]?.let { CaptionPicture(m.id, it, m.kind == ChatMedia.Kind.VIDEO, since.getOrPut(m.id, now)) }
        }
    }

    /** [changed]: there is one more to draw, or one less to wait for. */
    fun follow(scope: CoroutineScope, changed: () -> Unit) = scope.launch {
        pictures.files.collect { files ->
            drawn.keys.retainAll(files.keys)
            failed.retainAll(files.keys)
            since.keys.retainAll(files.keys)
            for ((id, file) in files) {
                if (file == null || id in drawn || id in failed) continue
                val media = pictures.full.look.value.all.find { it.id == id } ?: continue
                val bitmap = read(media, file)
                if (bitmap != null) drawn[id] = bitmap else failed += id
            }
            if (files.isNotEmpty()) changed()
        }
    }

    private companion object {
        fun small(media: ChatMedia, file: File, geo: ScreenGeometry): Bitmap? {
            val w = geo.px(geo.glass.w)
            if (media.kind == ChatMedia.Kind.IMAGE) return Pictures.load(file, budget = 2L * w * w)
            val reader = MediaMetadataRetriever()
            return try {
                reader.setDataSource(file.path)
                reader.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, w, w)
            } catch (_: RuntimeException) {
                null
            } finally {
                reader.release()
            }
        }
    }
}
