package io.github.muserooms.ui.call

import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import io.github.muserooms.state.USER_LINE

/** One paragraph of a conversation: whether the [user] said it, and whether it belongs to the [latest] exchange. */
internal data class CaptionParagraph(val text: String, val user: Boolean, val latest: Boolean)

/** Muse's newest reply, and anything the user said after it, is the latest; the paragraphs before it are older. */
internal fun captionParagraphs(text: String): List<CaptionParagraph> {
    val parts = text.split("\n\n")
    val current = parts.indexOfLast { !it.startsWith(USER_LINE) }.coerceAtLeast(0)
    return parts.mapIndexed { i, raw ->
        val user = raw.startsWith(USER_LINE)
        CaptionParagraph(if (user) raw.substring(1) else raw, user, latest = i >= current)
    }
}

/**
 * The latest paragraphs read bright; older ones dim.
 * What the user said is a step smaller and quieter than Muse's replies.
 */
internal fun emphasiseLatest(text: String): CharSequence {
    val out = SpannableStringBuilder()
    val flag = Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
    captionParagraphs(text).forEachIndexed { i, part ->
        if (i > 0) {
            val gap = out.length
            out.append("\n\n")
            // The blank line between paragraphs is a half-height gap, not a full empty line.
            out.setSpan(RelativeSizeSpan(0.45f), gap + 1, gap + 2, flag)
        }
        val start = out.length
        out.append(part.text)
        val end = out.length
        if (end == start) return@forEachIndexed
        val colour = when {
            part.user && part.latest -> 0xB3FFFFFF.toInt()
            part.user -> 0x59FFFFFF
            part.latest -> null
            else -> 0x73FFFFFF
        }
        colour?.let { out.setSpan(ForegroundColorSpan(it), start, end, flag) }
        if (part.user) out.setSpan(RelativeSizeSpan(0.85f), start, end, flag)
    }
    return out
}
