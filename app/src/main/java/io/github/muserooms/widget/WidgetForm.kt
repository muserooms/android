package io.github.muserooms.widget

import io.github.muserooms.base.CommandArgs
import io.github.muserooms.files.VmFiles
import io.github.muserooms.muse.protocol.CommandFailure
import java.time.LocalTime
import org.json.JSONArray
import org.json.JSONObject

/** What widget.save asks for, checked. */
internal class WidgetForm private constructor(
    val name: String, val path: String, val ext: String,
    val from: LocalTime?, val to: LocalTime?, val right: Boolean, val full: Boolean, val hosts: List<String>,
    /** The owner's names for it; null when left out, so those it has stay. */
    val words: List<String>?,
) {
    val zip = ext == "zip"
    val html = ext in WidgetStore.HTML_EXT
    val maxBytes = if (zip) MAX_ZIP else if (html) MAX_HTML else MAX_IMAGE

    companion object {
        private const val MAX_HTML = 2 * 1024 * 1024
        private const val MAX_IMAGE = 4 * 1024 * 1024
        private const val MAX_ZIP = 4 * 1024 * 1024
        const val MAX_WORDS = 10
        const val MAX_WORD = 16

        fun of(params: JSONObject): WidgetForm {
            val name = CommandArgs.name(params.optString("name", ""))
            val path = VmFiles.checkPath(params.optString("path", ""))
            val ext = path.substringAfterLast('.', "").lowercase()
            val page = ext == "zip" || ext in WidgetStore.HTML_EXT
            if (!page && ext !in CommandArgs.IMAGE_EXT) throw CommandFailure("unsupported", "Use a zip with index.html, an HTML page, or a PNG, JPEG or WebP picture")
            val fromRaw = params.optString("from", "")
            val toRaw = params.optString("to", "")
            val from = CommandArgs.time(fromRaw)
            val to = CommandArgs.time(toRaw)
            if ((fromRaw.isNotBlank() && from == null) || (toRaw.isNotBlank() && to == null) || ((from == null) != (to == null))) {
                throw CommandFailure("invalid_params", "Give both from and to as HH:MM, or neither")
            }
            // Such a window holds no time at all: the widget would never show.
            if (from != null && from == to) throw CommandFailure("invalid_params", "from and to are the same time")
            val right = choice(params, "side", "left", "right")
            val full = choice(params, "size", "card", "full")
            val hosts = WidgetHosts.parse(params.opt("hosts"))
            if (hosts.isNotEmpty() && !page) throw CommandFailure("invalid_params", "hosts are for HTML and zip widgets")
            return WidgetForm(name, path, ext, from, to, right, full, hosts, if (params.has("words")) words(params.opt("words")) else null)
        }

        /** False for [usual], which leaving it out also means; true for [other]. */
        private fun choice(params: JSONObject, key: String, usual: String, other: String): Boolean =
            when (params.optString(key, usual).trim().lowercase()) {
                usual, "" -> false
                other -> true
                else -> throw CommandFailure("invalid_params", "$key is $usual or $other")
            }

        /** The owner's names for a widget, as widget.save and widget.words take them: a few short words. */
        fun words(raw: Any?): List<String> {
            val arr = raw as? JSONArray ?: return emptyList()
            return (0 until arr.length()).mapNotNull { arr.optString(it).trim().takeIf { w -> w.isNotEmpty() && w.length <= MAX_WORD } }
                .distinct().take(MAX_WORDS)
        }
    }
}
