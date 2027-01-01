package io.github.muserooms.notice

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneOffset

/** What the iPhone said lately, kept for Muse to read. */
class NoticeLogTest {
    private val day = 24 * 60 * 60 * 1000L
    private fun e(at: Long, title: String, call: Boolean = false) = NoticeLog.Entry(at, call, "a.b", "App", title, "m")

    @Test fun keepsTheTimeAndAtMostTheLimit() {
        val log = NoticeLog(max = 3, keepMs = 2 * day)
        val now = 10 * day
        log.add(e(now - 3 * day, "old"), now)
        log.add(e(now - 3000, "a"), now)
        log.add(e(now - 2000, "b"), now)
        log.add(e(now - 1000, "c"), now)
        log.add(e(now, "d"), now)
        assertEquals(listOf("b", "c", "d"), log.entries.map { it.title })
        log.prune(now + 2 * day)
        assertEquals(emptyList<String>(), log.entries.map { it.title })
    }

    @Test fun listsNewestFirstWithLocalTimes() {
        val log = NoticeLog()
        val now = 1_767_000_000_000L
        log.add(e(now - 5 * 60_000L, "Alice"), now)
        log.add(e(now - 60_000L, "Bob"), now)
        val json = log.listJson(10, ZoneOffset.UTC, now)
        assertEquals(2, json.getInt("count"))
        val first = json.getJSONArray("items").getJSONObject(0)
        assertEquals("Bob", first.getString("title"))
        assertEquals("a.b", first.getString("bundle_id"))
        assertEquals(1, first.getInt("minutes_ago"))
        assertEquals(1, log.listJson(1, ZoneOffset.UTC, now).getInt("count"))
    }

    @Test fun callsAreNotAmongTheNotifications() {
        val log = NoticeLog()
        val now = 1_767_000_000_000L
        log.add(e(now - 2000, "Alice", call = true).copy(number = "03-0000-0000"), now)
        log.add(e(now - 1500, "Carol").copy(kind = NoticeKind.ACTIVE_CALL), now)  // a call in another app
        log.add(e(now - 1400, "Dave").copy(kind = NoticeKind.MISSED_CALL), now)
        log.add(e(now - 1000, "Bob"), now)
        val items = log.listJson(10, ZoneOffset.UTC, now).getJSONArray("items")
        assertEquals(listOf("Bob"), (0 until items.length()).map { items.getJSONObject(it).getString("title") })
        log.add(e(now - 500, "Alice").copy(kind = NoticeKind.ACTIVE_CALL), now)  // the same call, as a notification
        assertEquals(listOf("Alice", "Carol", "Dave"), log.calls().map { it.title })
    }

    @Test fun keepsAWeekByDefault() {
        val log = NoticeLog()
        val now = 30 * day
        log.add(e(now - 6 * day, "six days"), now)
        log.add(e(now - 8 * day, "eight days"), now)
        assertEquals(listOf("six days"), log.entries.map { it.title })
    }

    @Test fun survivesARestart() {
        val log = NoticeLog()
        val now = 5 * day
        log.add(e(now - 1000, "Alice").copy(subtitle = "携帯", phoneTime = "20261228T081500", kind = NoticeKind.INCOMING_CALL,
            number = "03-0000-0000", outcome = "answered", here = true, talkSeconds = 42), now)
        val again = NoticeLog()
        again.load(log.toJson(), now)
        assertEquals(log.entries, again.entries)
        again.load("not json", now)
        assertEquals(0, again.entries.size)
    }

    /** Kept by a version that knew the iPhone only, with Apple's numbers. */
    @Test fun whatAnOlderVersionKeptReadsAsTheIphones() {
        val log = NoticeLog()
        log.load("""[{"at":1000,"app":"a.b","title":"Mail","category":6},{"at":2000,"app":"a.b","title":"Alice","category":2},{"at":3000,"call":true,"title":"Bob"}]""", 4_000)
        assertEquals(listOf(NoticeKind.EMAIL, NoticeKind.MISSED_CALL, NoticeKind.OTHER), log.entries.map { it.kind })
        assertEquals(setOf(NoticeSource.IPHONE), log.entries.map { it.source }.toSet())
        assertEquals(listOf("Alice", "Bob"), log.calls().map { it.title })
        assertEquals("email", log.listJson(10, ZoneOffset.UTC, 4_000).getJSONArray("items").getJSONObject(0).getString("category"))
    }

    /** The owner allows Muse to read the iPhone's: what else is kept is not in the answer. */
    @Test fun anotherSourcesAreKeptButNotForMuse() {
        val log = NoticeLog()
        log.add(e(1_000, "Update").copy(source = NoticeSource("other")), 3_000)
        log.add(e(1_500, "Call").copy(kind = NoticeKind.MISSED_CALL, source = NoticeSource("other")), 3_000)
        log.add(e(2_000, "Alice"), 3_000)
        val again = NoticeLog().apply { load(log.toJson(), 3_000) }
        assertEquals(listOf("other", "other", "iphone"), again.entries.map { it.source.name })
        assertEquals(1, again.listJson(10, ZoneOffset.UTC, 3_000).getInt("count"))
        assertEquals(emptyList<String>(), again.calls().map { it.title })
    }

    @Test fun whatIsReadLateComesFirst() {
        val kept = NoticeLog().apply { add(e(1_000, "a"), 1_000) }.toJson()
        val log = NoticeLog().apply { add(e(2_000, "b"), 2_000); addEarlier(kept, 2_000) }
        assertEquals(listOf("a", "b"), log.entries.map { it.title })
    }
}
