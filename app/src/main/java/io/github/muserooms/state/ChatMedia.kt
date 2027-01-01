package io.github.muserooms.state

/** A picture or a video that came in a conversation. [source]: a file on Muse's VM, or an https address. */
data class ChatMedia(val id: String, val kind: Kind, val source: String, val title: String = "") {
    enum class Kind { IMAGE, VIDEO }
}

/** Starts the last line of a caption paragraph whose message came with pictures: their ids follow, parted by commas. */
const val PICTURES_LINE = '\u2064'

/** [media] as the end of their message's paragraph. */
internal fun picturesLine(media: List<ChatMedia>): String = if (media.isEmpty()) "" else PICTURES_LINE + media.joinToString(",") { it.id }

/** A paragraph's words, and the ids of its pictures. */
internal fun partPictures(paragraph: String): Pair<String, List<String>> {
    val at = paragraph.indexOf(PICTURES_LINE)
    return if (at < 0) paragraph to emptyList() else paragraph.take(at).trimEnd('\n') to paragraph.substring(at + 1).split(',').filter { it.isNotEmpty() }
}
