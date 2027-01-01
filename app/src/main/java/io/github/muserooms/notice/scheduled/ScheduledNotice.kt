package io.github.muserooms.notice.scheduled

import io.github.muserooms.muse.protocol.CommandFailure
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** A widget Muse is asked for each day, or on [days], in time to show from [at] to [until]. [lastRun] is the day of the last showing it was asked for. */
internal data class ScheduledNotice(
    val name: String,
    val at: LocalTime,
    val until: LocalTime,
    val days: Set<DayOfWeek>,
    val side: String,
    val size: String,
    val request: String,
    val lastRun: LocalDate?,
) {
    /**
     * The day whose showing is to be asked for at [now], if any. Near midnight it is not always today's: a 00:05 notice asks at 23:55,
     * and one of 23:55 may still be late at 00:20.
     */
    fun dueDay(now: LocalDateTime): LocalDate? = (-1L..1L).map(now.toLocalDate()::plusDays).firstOrNull { day ->
        val ask = LocalDateTime.of(day, at).minusMinutes(LEAD_MINUTES)
        (days.isEmpty() || day.dayOfWeek in days) && lastRun != day &&
            !now.isBefore(ask) && !now.isAfter(ask.plusMinutes(LATE_LIMIT_MINUTES))
    }

    /** Whether it is for other days than the one on which its showing, daily from [from], began. */
    fun rests(from: LocalTime, now: LocalDateTime): Boolean {
        val began = if (now.toLocalTime() >= from) now.toLocalDate() else now.toLocalDate().minusDays(1)
        return days.isNotEmpty() && began.dayOfWeek !in days
    }

    /** The message the device sends Muse when it is due. */
    fun message(): String =
        "[Echo Show scheduled notice \"$name\"] $request\n" +
            "Make it now and save it with widget.save: name \"$name\", side $side, size $size, " +
            "from $at, to $until. If it is already a zip widget that reads data.json, just send new data with widget.save_data. " +
            "Keep it short and readable from 2 m. " +
            "This is an automatic request from the Echo Show; no reply in this chat is needed."

    companion object {
        /** The device asks this long before the time to show, so the widget is ready by then. */
        const val LEAD_MINUTES = 10L
        /** A request more than this late (the device was off) is skipped until the next day. */
        private const val LATE_LIMIT_MINUTES = 60L

        /** Without an end of its own, a notice shows for three hours. */
        fun endAfter(at: LocalTime): LocalTime = at.plusHours(3)

        /** "mon,tue" as days; none when empty, `invalid_params` when one is not a day. */
        fun days(raw: String): Set<DayOfWeek> {
            val parts = raw.split(',', ' ').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
            return parts.map { p ->
                DayOfWeek.values().firstOrNull { it.name.lowercase().startsWith(p.take(3)) && p.length >= 3 }
                    ?: throw CommandFailure("invalid_params", "days are like mon,tue,wed")
            }.toSet()
        }

        /** [days] as Muse writes them: "mon,tue". */
        fun words(days: Set<DayOfWeek>): String = days.joinToString(",") { it.name.take(3).lowercase() }
    }
}
