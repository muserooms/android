package io.github.muserooms.ui

import io.github.muserooms.screen.ScreenGeometry
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

internal data class StandbyClock(
    val enabled: Boolean = true,
    val seconds: Boolean = false,
    val large: Boolean = false,
) {
    val size = if (large) 96 else 60
    val top = if (large) 6 else 16
    val height = if (large) 114 else 70
    val dateTop = if (large) 120 else 84
    private val formatter = DateTimeFormatter.ofPattern(if (seconds) "HH:mm:ss" else "HH:mm")

    fun time(now: LocalDateTime): String = formatter.format(now)

    // A card moves Muse to the other side. Otherwise leave the centre of the scene free.
    fun width(geo: ScreenGeometry, start: Int, card: Boolean): Int {
        val edge = if (card) geo.leftPaneX + geo.paneW
            else geo.designW / 2 - (geo.characterHalf / geo.scale).toInt() - 8
        return (edge - start).coerceAtLeast(100)
    }

    fun delayMillis(now: Long): Long {
        val period = if (seconds) 1000L else 60_000L
        return period - now % period
    }
}
