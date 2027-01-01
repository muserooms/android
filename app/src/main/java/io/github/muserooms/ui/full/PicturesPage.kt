package io.github.muserooms.ui.full

import android.content.Context
import io.github.muserooms.files.Pictures
import io.github.muserooms.state.ChatMedia
import io.github.muserooms.talk.pictures.FullPictures
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Shows the picture that [pictures] says on the [page]. [make]: what it looks like there, or null when it cannot be had. */
internal class PicturesPage(
    private val page: FullPage,
    private val pictures: FullPictures,
    private val make: suspend (ChatMedia, FullContent.Place) -> FullContent?,
) : FullPage.Asker {
    fun follow(scope: CoroutineScope) = scope.launch {
        pictures.look.map { l -> l.shown?.let { it to FullContent.Place(l.at!!, l.all.size) } }.distinctUntilChanged().collectLatest { now ->
            val content = now?.let { (media, place) -> make(media, place) }
            when {
                content != null -> page.show(content, by = this@PicturesPage)
                now != null -> pictures.close()
                else -> page.hide(by = this@PicturesPage)
            }
        }
    }

    override fun close() = pictures.close()
    override fun step(by: Int) = pictures.step(by)
}

/** [media] as it looks on the whole screen, from its [file]; null when there is none or it cannot be read. */
internal suspend fun chatPicture(context: Context, file: File?, media: ChatMedia, place: FullContent.Place): FullContent? = when {
    file == null -> null
    media.kind == ChatMedia.Kind.VIDEO -> FullVideo(context, file, media.title, place)
    else -> withContext(Dispatchers.IO) { Pictures.load(file) }?.let { FullPicture(context, it, media.title, place) }
}
