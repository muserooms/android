package io.github.muserooms.ui.full

import io.github.muserooms.state.ChatMedia
import io.github.muserooms.talk.pictures.FullPictures
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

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
