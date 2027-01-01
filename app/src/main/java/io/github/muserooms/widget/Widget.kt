package io.github.muserooms.widget

import io.github.muserooms.screen.ScreenGeometry
import java.io.File
import java.time.LocalTime

/** A small card Muse made, shown under the clock on standby. */
data class Widget(
    val name: String, val file: File, val html: Boolean, val from: LocalTime?, val to: LocalTime?, val stamp: Long,
    /** On the right of Muse, with the clock; else on the left. */
    val right: Boolean = false,
    /** The whole side column (448x360 on a 960x480 screen, under the Muse mark) in place of the clock, else a card under it. */
    val full: Boolean = false,
    /** A folder unpacked from a zip: [file] is its index.html, beside its scripts, styles and data. */
    val bundle: Boolean = false,
    /** The outside hosts this widget asked for, and the owner's answers. Nothing else is reachable. */
    val hosts: WidgetHosts = WidgetHosts(),
    /** What the owner calls it, e.g. 天気予報: "Hey Muse, 天気予報を表示して" shows it (a quick action). */
    val words: List<String> = emptyList(),
) {
    /** Whether the daily window holds [now]; a window may run past midnight. */
    fun scheduledAt(now: LocalTime): Boolean {
        val f = from ?: return false
        val t = to ?: return false
        return if (f <= t) now >= f && now < t else now >= f || now < t
    }
}

/** A widget's page size in CSS px, e.g. "448x280" (on a 960x480 screen). */
internal fun ScreenGeometry.widgetSize(full: Boolean): String = widgetCss(full).let { (w, h) -> "${w}x$h" }
