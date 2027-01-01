package io.github.muserooms.notice.scheduled

import io.github.muserooms.FakeContext
import io.github.muserooms.assertRefused
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.run
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/** Scheduled notices over their life: set by Muse, asked for once, and kept over a restart. */
class NoticeCommandsTest {
    @get:Rule val temp = TemporaryFolder()
    private var paired = true
    private val app by lazy { FakeContext(temp.root) }
    private val file get() = File(temp.root, "notices.json")
    private val commands = NoticeCommands(NoticeControls) { if (!paired) throw CommandFailure("unpaired", "This Muse is not paired with the device") }.all()

    @Before fun start() = NoticeControls.load(app)

    @After fun forget() { file.delete(); NoticeControls.load(app) }

    private fun soon(minutes: Long): LocalDateTime = LocalDateTime.now().truncatedTo(ChronoUnit.MINUTES).plusMinutes(minutes)
    private fun schedule(name: String, at: LocalDateTime = soon(120), vararg more: Pair<String, Any?>) =
        commands.run("notice.schedule", "name" to name, "time" to at.toLocalTime().toString(), "request" to "Top news", *more)

    /** 2030-01-04 is a Friday. */
    @Test fun theWidgetOfANoticeForSomeDaysRestsOnTheOthers() {
        schedule("news", more = arrayOf("days" to "mon,fri"))
        schedule("weather")
        fun rests(name: String, from: String, day: Int, time: String) =
            NoticeControls.restsNow(name, LocalTime.parse(from), LocalDateTime.of(2030, 1, day, 0, 0).with(LocalTime.parse(time)))
        assertFalse(rests("news", "07:00", 4, "08:00"))
        assertTrue("Saturday", rests("news", "07:00", 5, "08:00"))
        assertFalse("Friday's, past midnight", rests("news", "22:00", 5, "01:00"))
        assertTrue("Sunday's, past midnight", rests("news", "22:00", 7, "01:00"))
        assertFalse("every day", rests("weather", "07:00", 5, "08:00"))
        assertFalse("no notice", rests("calendar", "07:00", 5, "08:00"))
    }

    @Test fun itIsAskedForOnceEvenAfterARestart() {
        val at = soon(120)
        schedule("news", at)
        val time = at.minusMinutes(ScheduledNotice.LEAD_MINUTES)
        assertTrue(NoticeControls.takeDue(time.minusMinutes(1)).isEmpty())
        assertEquals(listOf("news"), NoticeControls.takeDue(time).map { it.name })
        assertTrue(NoticeControls.takeDue(time.plusMinutes(1)).isEmpty())
        NoticeControls.settled(NoticeControls.all().single())
        start()
        assertTrue(NoticeControls.takeDue(time.plusMinutes(1)).isEmpty())
        assertEquals(1, NoticeControls.takeDue(time.plusDays(1)).size)
    }

    /** An update restarts the app while Muse is still being woken for it. */
    @Test fun oneThatWasOnItsWayWhenTheAppStoppedIsSentAfterwards() {
        val at = soon(120)
        schedule("news", at)
        val time = at.minusMinutes(ScheduledNotice.LEAD_MINUTES)
        NoticeControls.takeDue(time)
        // Something else is saved meanwhile.
        schedule("weather", at.plusHours(2))
        start()
        assertEquals(listOf("news"), NoticeControls.takeDue(time.plusMinutes(2)).map { it.name })
    }

    @Test fun oneSetAfterItsAskTimeStartsTheNextDay() {
        val at = soon(5)
        schedule("news", at)
        assertTrue(NoticeControls.takeDue(LocalDateTime.now()).isEmpty())
        assertEquals(1, NoticeControls.takeDue(at.plusDays(1).minusMinutes(5)).size)
    }

    @Test fun theSameNameReplacesItAndEightIsTheMost() {
        for (i in 1..8) schedule("n$i")
        assertRefused("full") { schedule("n9") }
        schedule("n8", more = arrayOf("side" to "right"))
        assertEquals(8, NoticeControls.all().size)
        assertEquals("right", NoticeControls.named("n8")?.side)
        commands.run("notice.remove", "name" to "n1")
        schedule("n9")
        start()
        assertEquals((2..9).map { "n$it" }.toSet(), NoticeControls.all().map { it.name }.toSet())
    }

    @Test fun whatCannotBeSavedIsNotCalledSaved() {
        schedule("news")
        file.delete()
        File(file, "in the way").mkdirs()
        assertRefused("failed") { schedule("weather") }
        assertRefused("failed") { commands.run("notice.remove", "name" to "news") }
        assertEquals("the list stays as it was", listOf("news"), NoticeControls.all().map { it.name })
        file.deleteRecursively()
    }

    @Test fun theListTellsWhatWasSetAndNotWhenItLastRan() {
        val at = soon(5)
        schedule("news", at, "days" to "mon,fri", "side" to "right")
        val listed = commands.run("notice.list").getJSONArray("notices").getJSONObject(0)
        assertEquals("news", listed.getString("name"))
        assertEquals(at.toLocalTime().toString(), listed.getString("time"))
        assertEquals("mon,fri", listed.getString("days"))
        assertEquals("right", listed.getString("side"))
        assertEquals("Top news", listed.getString("request"))
        assertFalse(listed.has("last_run"))
    }

    @Test fun anotherOwnersMuseCannotSetSeeOrStopThem() {
        schedule("news")
        paired = false
        assertRefused("unpaired") { schedule("spam") }
        assertRefused("unpaired") { commands.run("notice.list") }
        assertRefused("unpaired") { commands.run("notice.remove", "name" to "news") }
        assertEquals(listOf("news"), NoticeControls.all().map { it.name })
    }

    @Test fun whatDoesNotReadIsRefusedAndNotKept() {
        for (bad in listOf("until" to "25:00", "days" to "someday", "side" to "top", "size" to "huge", "request" to " ", "request" to "x".repeat(601), "time" to "7 am")) {
            assertRefused("invalid_params") { schedule("news", more = arrayOf(bad)) }
        }
        val at = soon(120)
        assertRefused("invalid_params") { schedule("news", at, "until" to at.toLocalTime().toString()) }
        assertRefused("not_found") { commands.run("notice.remove", "name" to "news") }
        assertTrue(NoticeControls.all().isEmpty())
    }

    @Test fun aDamagedEntryDoesNotTakeTheOthersAlong() {
        file.writeText("""{"notices":[{"name":"Bad Name","time":"07:00"},{"name":"late"},7,{"name":"news","time":"07:00","days":"mon,??","request":"Top news","last_run":"x"}]}""")
        start()
        val kept = NoticeControls.all().single()
        assertEquals("news", kept.name)
        assertNull(kept.lastRun)
        file.writeText("{\"notices\":[")
        start()
        assertTrue(NoticeControls.all().isEmpty())
    }

    @Test fun theChatStaysTheSameUntilItIsGivenUp() {
        val chat = NoticeControls.chat()
        start()
        assertEquals(chat, NoticeControls.chat())
        NoticeControls.resetChat()
        assertNotEquals(chat, NoticeControls.chat())
        // Anything but an ID of ours is not written to.
        file.writeText("""{"chat":"main"}""")
        start()
        assertNotEquals("main", NoticeControls.chat())
    }
}
