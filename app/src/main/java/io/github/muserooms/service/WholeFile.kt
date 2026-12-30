package io.github.muserooms.service

import java.io.File

/** Replaces the file with [text] in one step: a power cut in the middle of writing would lose what was there. False when it could not be saved. */
internal fun File.replaceWith(text: String): Boolean {
    val next = File(parentFile, ".$name.tmp")
    val saved = runCatching { next.writeText(text); next.renameTo(this) }.getOrDefault(false)
    if (!saved) next.delete()
    return saved
}
