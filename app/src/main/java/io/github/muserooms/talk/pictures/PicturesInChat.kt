package io.github.muserooms.talk.pictures

import io.github.muserooms.state.ChatMedia
import org.json.JSONArray
import org.json.JSONObject

/** Finds the pictures and videos that Muse put in the chat. */
internal object PicturesInChat {
    const val EVENT = "delta.presentation"
    /** A chat that holds more in one message than anybody looks through. */
    private const val MOST = 12
    private val SCHEME = Regex("^([A-Za-z][A-Za-z0-9+.-]*)://")
    private val IMAGES = setOf("png", "jpg", "jpeg", "webp", "gif")
    private val VIDEOS = setOf("mp4", "webm", "mov", "m4v")

    /**
     * Those in the [payload] of an [EVENT]: `{"id", "kind": "image", "data": {"images": [{"path", "mime", "label", "missing"}]}}`, the paths
     * on Muse's VM. Whatever the list is called, what is in it counts. Presentations of other kinds have none.
     */
    fun of(payload: JSONObject): List<ChatMedia> {
        val id = payload.optString("id").ifEmpty { return emptyList() }
        val data = payload.optJSONObject("data") ?: return emptyList()
        return data.keys().asSequence().mapNotNull { data.opt(it) as? JSONArray }
            .flatMap { list -> (0 until list.length()).asSequence().mapNotNull(list::optJSONObject) }
            .mapNotNull(::media).distinct().take(MOST).toList()
            .mapIndexed { i, (kind, path, title) -> ChatMedia("$id-$i".replace(',', '-'), kind, path, title) }
    }

    private fun media(item: JSONObject): Triple<ChatMedia.Kind, String, String>? {
        if (item.optBoolean("missing")) return null
        val path = pathOnVm(item.opt("path") as? String ?: return null) ?: return null
        val mime = item.optString("mime").lowercase()
        val ext = path.substringAfterLast('.', "").lowercase()
        val kind = when {
            mime.startsWith("image/") || mime.isEmpty() && ext in IMAGES -> ChatMedia.Kind.IMAGE
            mime.startsWith("video/") || mime.isEmpty() && ext in VIDEOS -> ChatMedia.Kind.VIDEO
            else -> return null
        }
        return Triple(kind, path, (item.opt("label") as? String).orEmpty().trim())
    }

    /** The path within the VM's own folder; null for an address elsewhere. */
    private fun pathOnVm(raw: String): String? {
        val scheme = SCHEME.find(raw)
        if (scheme?.groupValues?.get(1)?.lowercase() in setOf("http", "https")) return null
        return raw.removeRange(0, scheme?.value?.length ?: 0).trimStart('/')
            .takeIf { p -> p.isNotEmpty() && p.split('/').none { it == ".." } && p.none { it < ' ' } }
    }
}
