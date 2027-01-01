package io.github.muserooms.phone

import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.MuseReads
import io.github.muserooms.ask.OwnerAsk
import io.github.muserooms.assertRefused
import io.github.muserooms.base.FeatureScope
import io.github.muserooms.command.noSensors
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.phone.calls.PastCall
import io.github.muserooms.run
import io.github.muserooms.service.MuseRoomsRuntime
import java.time.ZoneOffset
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What Muse gets of the owner's phone, and what is refused before the owner is bothered with a question. */
class PhoneCommandsTest {
    /** An Echo Show that has neither the phone's contacts nor its call history. */
    private var app: Context? = object : ContextWrapper(null) {
        override fun checkSelfPermission(permission: String) = PackageManager.PERMISSION_DENIED
    }
    private var paired = true
    private val sent = mutableListOf<Int>()
    private val notices = PhoneNotices({ null }) { null }
    private val phone = FakeAskedPhone()
    private val session = LinkSession(noiseHost = "localhost", vmId = "vm", vmAuthToken = "token", device = MuseRoomsRuntime.buildDeviceDescription("test"))
    private val commands = PhoneFeature({ phone }, { notices }, { PhoneNearby { phone } }, { noSensors() }) { _, number -> sent += number; JSONObject() }
        .commands(FeatureScope(session, { if (!paired) throw CommandFailure("unpaired", "This Muse is not paired with the device") }, { app }))

    @After fun forget() = MuseReadGate.forgetOwner()

    @Test fun whatMakesNoSenseIsRefusedWithoutAskingTheOwner() {
        assertRefused("invalid_params") { commands.run("phone.calls", "kind" to "rejected") }
        for (query in listOf("", " - ", "()")) assertRefused("invalid_params") { commands.run("phone.contacts", "query" to query) }
        assertRefused("unavailable") { commands.run("phone.contacts", "query" to "Hanako") }
        assertRefused("unavailable") { commands.run("phone.hang_up") }
        app = null
        for (command in listOf("phone.calls", "phone.contacts")) assertRefused("unavailable") { commands.run(command, "query" to "Hanako") }
        assertNull(MuseReadGate.question.value)
    }

    @Test fun theCallHistoryNeedsTheOwnersYes() = runBlocking {
        val asked = async(start = CoroutineStart.UNDISPATCHED) { runCatching { PhoneLists.calls(app, notices, null, "", 20) } }
        val question = MuseReadGate.question.value!!
        assertEquals(MuseReads.CALLS, question.what)
        question.answer(OwnerAsk.Answer.DENY)
        assertEquals("declined", (asked.await().exceptionOrNull() as CommandFailure).code)
    }

    /** Each about the thing it reads: a yes to one is no yes to another. */
    @Test fun whatIsReadOfThePhoneNeedsTheOwnersYesToThatVeryThing() {
        for ((command, what) in listOf("phone.notifications" to MuseReads.NOTICES, "phone.nearby" to MuseReads.NEARBY, "phone.nearby_log" to MuseReads.NEARBY)) {
            MuseReads.entries.filter { it != what }.forEach { MuseReadGate.setAlways(it, true) }
            val told = CompletableFuture.supplyAsync { runCatching { commands.run(command) }.exceptionOrNull() }
            val end = System.nanoTime() + 5_000_000_000L
            while (MuseReadGate.question.value == null && !told.isDone && System.nanoTime() < end) Thread.sleep(2)
            val question = MuseReadGate.question.value
            assertEquals(command, what, question?.what)
            question!!.answer(OwnerAsk.Answer.DENY)
            assertEquals(command, "declined", (told.get(5, TimeUnit.SECONDS) as CommandFailure).code)
            MuseReadGate.forgetOwner()
        }
    }

    @Test fun onlyTheLastFiveRecordingsCanBeAskedFor() {
        for (number in listOf(null, 2, -3, 9, "two")) commands.run("phone.recording", "call" to number)
        assertEquals(listOf(1, 2, 1, 5, 1), sent)
    }

    @Test fun anotherOwnersMuseGetsNothing() {
        paired = false
        for (command in commands.map { it.name }) assertRefused("unpaired") { commands.run(command, "query" to "Hanako", "to" to "090-0000-0001") }
        assertTrue(sent.isEmpty())
        assertNull(phone.callOut.card.value)
    }

    @Test fun theHistoryTellsOnlyWhatIsKnownAndHowManyThereAre() {
        val now = 10 * 60_000L
        val calls = listOf(
            PastCall(now + 5_000L, PastCall.Kind.MISSED, ""),
            PastCall(0L, PastCall.Kind.ANSWERED, "090-0000-0001", name = "Hanako", talkSeconds = 65, here = true),
            PastCall(0L, PastCall.Kind.OUTGOING, "090-0000-0002", app = "Sample Calls", talkSeconds = 30),
        )
        val told = PhoneLists.callsJson(calls, 2, ZoneOffset.UTC, now)
        assertEquals(3, told.getInt("total"))
        val list = told.getJSONArray("calls")
        assertEquals(2, list.length())
        val withheld = list.getJSONObject(0)
        // The phone's clock may be ahead of this one.
        assertEquals(0, withheld.getInt("minutes_ago"))
        for (key in listOf("name", "number", "app", "talk_seconds", "talked_on")) assertFalse(key, withheld.has(key))
        val hanako = list.getJSONObject(1)
        assertEquals("1970-01-01 00:00", hanako.getString("time"))
        assertEquals(10, hanako.getInt("minutes_ago"))
        assertEquals("echo_show", hanako.getString("talked_on"))
        val inAnApp = PhoneLists.callsJson(calls, 20, ZoneOffset.UTC, now).getJSONArray("calls").getJSONObject(2)
        assertEquals("Sample Calls", inAnApp.getString("app"))
        assertEquals("iphone", inAnApp.getString("talked_on"))
    }
}
