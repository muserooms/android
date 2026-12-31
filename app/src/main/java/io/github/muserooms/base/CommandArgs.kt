package io.github.muserooms.base

import io.github.muserooms.muse.protocol.CommandFailure
import java.time.LocalTime

/** Checks for the arguments Muse sends with the room, widget and notice commands. */
internal object CommandArgs {
    /** A saved item's name: lowercase letters, digits, - or _, up to 32 characters. */
    private val NAME = Regex("[a-z0-9_-]{1,32}")

    /** Picture files the screen shows as they are. */
    val IMAGE_EXT = setOf("png", "jpg", "jpeg", "webp")

    fun isName(raw: String): Boolean = NAME.matches(raw)

    /** [raw] trimmed and in lowercase, or `invalid_params` when it is not a name. */
    fun name(raw: String): String {
        val name = raw.trim().lowercase()
        if (!NAME.matches(name)) throw CommandFailure("invalid_params", "Use a name of lowercase letters, digits, - or _")
        return name
    }

    /** "7:30" or "07:30" as a time of day; null when empty or not a time. */
    fun time(raw: String): LocalTime? =
        raw.trim().takeIf { it.isNotEmpty() }?.let { runCatching { LocalTime.parse(if (it.length == 4) "0$it" else it) }.getOrNull() }
}
