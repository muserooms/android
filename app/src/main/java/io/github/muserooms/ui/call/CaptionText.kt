package io.github.muserooms.ui.call

import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import io.github.muserooms.state.USER_LINE
import io.github.muserooms.state.partPictures

/** One paragraph of a conversation: whether the [user] said it, and whether it belongs to the [latest] exchange. */
internal data class CaptionParagraph(val text: String, val user: Boolean, val latest: Boolean, val pictures: List<String> = emptyList())

/** Muse's newest reply, and anything the user said after it, is the latest; the paragraphs before it are older. */
internal fun captionParagraphs(text: String): List<CaptionParagraph> {
    val parts = text.split("\n\n")
    val current = parts.indexOfLast { !it.startsWith(USER_LINE) }.coerceAtLeast(0)
    return parts.mapIndexed { i, raw ->
        val user = raw.startsWith(USER_LINE)
        val (said, pictures) = partPictures(raw)
        CaptionParagraph(if (user) said.substring(1) else said, user, latest = i >= current, pictures)
    }
}

/**
 * The latest paragraphs read bright; older ones dim.
 * What the user said is a step smaller and quieter than Muse's replies. [draw] puts a paragraph's pictures under its words.
 */
internal fun emphasiseLatest(text: String, draw: SpannableStringBuilder.(List<String>) -> Unit = {}): CharSequence {
    val out = SpannableStringBuilder()
    val flag = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
    captionParagraphs(text).forEach { part ->
        val pictures = SpannableStringBuilder().apply { if (part.pictures.isNotEmpty()) draw(part.pictures) }
        // Only pictures, and they are still on their way.
        if (part.text.isEmpty() && part.pictures.isNotEmpty() && pictures.isEmpty()) return@forEach
        if (out.isNotEmpty()) {
            val gap = out.length
            out.append("\n\n")
            // The blank line between paragraphs is a half-height gap, not a full empty line.
            out.setSpan(RelativeSizeSpan(0.45f), gap + 1, gap + 2, flag)
        }
        val start = out.length
        out.append(part.text)
        val end = out.length
        if (pictures.isNotEmpty()) {
            if (end > start) out.append("\n")
            out.append(pictures)
        }
        if (end == start) return@forEach
        val colour = when {
            part.user && part.latest -> 0xB3FFFFFF.toInt()
            part.user -> 0x59FFFFFF
            part.latest -> null
            else -> 0x73FFFFFF
        }
        colour?.let { out.setSpan(ForegroundColorSpan(it), start, end, flag) }
        if (part.user) out.setSpan(RelativeSizeSpan(0.85f), start, end, flag)
    }
    out.endAfterPicture()
    return out
}
