package io.github.muserooms.notice.scheduled

import io.github.muserooms.talk.chat.ChatFailure
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoticeScheduleTest {
    private fun notice(at: String, days: Set<DayOfWeek> = emptySet(), last: LocalDate? = null) =
        ScheduledNotice("news", LocalTime.parse(at), LocalTime.parse(at).plusHours(3), days, "left", "card", "news", last)

    // 2026-12-28 is a Monday.
    private fun at(time: String, day: Int = 28) = LocalDateTime.of(2026, 12, day, 0, 0).with(LocalTime.parse(time))

    private fun isDue(n: ScheduledNotice, now: LocalDateTime) = n.dueDay(now) != null

    @Test fun asksTenMinutesBefore() {
        assertFalse(isDue(notice("07:00"), at("06:49")))
        assertTrue(isDue(notice("07:00"), at("06:50")))
        assertTrue(isDue(notice("07:00"), at("07:30")))
    }

    @Test fun skipsWhenAnHourLate() {
        assertFalse(isDue(notice("07:00"), at("07:51")))
    }

    @Test fun onceADay() {
        assertFalse(isDue(notice("07:00", last = LocalDate.of(2026, 12, 28)), at("06:55")))
        assertTrue(isDue(notice("07:00", last = LocalDate.of(2026, 12, 27)), at("06:55")))
    }

    @Test fun onlyOnItsDays() {
        val weekdays = ScheduledNotice.days("mon,tue,wed,thu,fri")
        assertEquals(5, weekdays.size)
        assertTrue(isDue(notice("07:00", weekdays), at("06:55", 28)))
        assertFalse(isDue(notice("07:00", weekdays), at("06:55", 27)))
    }

    @Test fun justAfterMidnightAsksTheEveningBefore() {
        // A 00:05 notice for Monday is asked for at 23:55 on Sunday.
        val n = notice("00:05", setOf(DayOfWeek.MONDAY))
        assertTrue(isDue(n, at("23:55", 27)))
        assertFalse(isDue(n.copy(lastRun = LocalDate.of(2026, 12, 28)), at("23:56", 27)))
    }

    /** A late evening's notice whose link came back only after midnight. */
    @Test fun anEveningsNoticeMayBeLateAfterMidnight() {
        val n = notice("23:55", setOf(DayOfWeek.SUNDAY))
        assertTrue(isDue(n, at("00:40", 28)))
        assertFalse("an hour late", isDue(n, at("00:46", 28)))
        assertFalse("asked for before midnight", isDue(n.copy(lastRun = LocalDate.of(2026, 12, 27)), at("00:40", 28)))
        assertFalse("Saturday's is not one of them", isDue(n, at("00:40", 27)))
    }

    @Test fun sentAgainOnlyWhenItSurelyNeverArrived() {
        for (said in listOf("WebSocket not connected", "WebSocket send failed", "Chat request rejected", "Chat request refused: HTTP 404"))
            assertTrue(said, ChatFailure.neverArrived(java.io.IOException(said)))
        for (said in listOf("Noise session ended", "Noise send failed", "Chat request refused: HTTP 504", "Invalid chat response", null))
            assertFalse("$said", ChatFailure.neverArrived(java.io.IOException(said)))
        assertFalse(ChatFailure.refused(java.io.IOException("WebSocket not connected")))
    }

    @Test fun triesThreeTimesForOneShowing() {
        val notices = NoticeControls()
        val monday = notice("07:00", last = LocalDate.of(2026, 12, 27)).copy(name = "tries")
        assertEquals(listOf(true, true, false), List(3) { notices.sendAgain(monday) })
        assertTrue(notices.sendAgain(monday.copy(lastRun = LocalDate.of(2026, 12, 28))))
    }
}
