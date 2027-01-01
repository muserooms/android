package io.github.muserooms.ui.call

import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import io.github.muserooms.room.Pictures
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
) {
    private val drawn = HashMap<String, Bitmap>()

    /** Those of [ids] in their order; one that is still on its way keeps its place, one that cannot be had is left out. */
    fun of(ids: List<String>): List<CaptionPicture> {
        val files = pictures.files.value
        return ids.mapNotNull { id ->
            val media = pictures.full.look.value.all.find { it.id == id } ?: return@mapNotNull null
            if (id in files && id !in drawn && (files[id] == null || id in failed)) return@mapNotNull null
            CaptionPicture(id, drawn[id], media.kind == ChatMedia.Kind.VIDEO)
        }
    }

    private val failed = HashSet<String>()

    /** [changed]: there is one more to draw, or one less to wait for. */
    fun follow(scope: CoroutineScope, changed: () -> Unit) = scope.launch {
        pictures.files.collect { files ->
            drawn.keys.retainAll(files.keys)
            failed.retainAll(files.keys)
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
