package io.github.muserooms.notice

import io.github.muserooms.FakeContext
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.MuseReads
import io.github.muserooms.notice.iphone.PhoneNotice
import io.github.muserooms.notice.iphone.iPhoneNoticeId
import io.github.muserooms.notice.iphone.toNotice
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The iPhone's notices: what the owner turned off is neither shown nor kept for Muse. */
class PhoneNoticesTest {
    private companion object {
        const val CHAT = "com.example.chat"
        const val NEWS = "com.example.news"
        const val MUSE = "com.facebook.hatch"
        /** What Muse says in the conversation; null with none open. */
        var talk: List<String>? = null

        /** The app takes the first one only, and works on in the background: it stays until the end. */
        val app = FakeContext(Files.createTempDirectory("notices").toFile()).also { ctx ->
            java.lang.Runtime.getRuntime().addShutdownHook(Thread { ctx.filesDir.deleteRecursively() })
            // With an icon there, none is asked for over the network.
            for (id in listOf(CHAT, NEWS)) File(ctx.filesDir, "app_icons/$id.png").apply { parentFile!!.mkdirs(); writeText("") }
            PhoneNotices.initialize(ctx) { talk }
        }
    }

    private val shown get() = PhoneNotices.shown.value.map { it.title }

    @Before fun aNewOwner() { app; forget() }

    @After fun forget() {
        talk = null
        runBlocking { PhoneNotices.forgetOwner() }
        PhoneNotices.setEnabled(true)
        for (uid in 1..9) PhoneNotices.remove(iPhoneNoticeId(uid))
    }

    private fun notice(uid: Int, app: String, title: String) = PhoneNotice(uid, app, app.substringAfterLast('.'), title, "Hello", "Hello\nthere").toNotice()

    private fun forMuse() = runBlocking { PhoneNotices.listForMuse(10) }.getJSONArray("items").let { a -> (0 until a.length()).map { a.getJSONObject(it).getString("title") } }

    @Test fun anAppTurnedOffIsNeitherShownNorKept() {
        PhoneNotices.add(notice(1, CHAT, "Alice"))
        PhoneNotices.add(notice(2, NEWS, "Rain"))
        PhoneNotices.setAppOn(CHAT, false)
        PhoneNotices.add(notice(3, CHAT, "Bob"))
        assertEquals(listOf("Rain", "Alice"), shown)
        assertEquals(2, PhoneNotices.logSize())
        // Still in the list, to turn on again.
        assertEquals(mapOf("chat" to false, "news" to true), PhoneNotices.apps.value.associate { it.name to it.on })
        PhoneNotices.setAppOn(CHAT, true)
        PhoneNotices.add(notice(4, CHAT, "Carol"))
        assertEquals("Carol", shown.first())
    }

    @Test fun allTurnedOffKeepsNothingButStillLearnsTheApps() {
        PhoneNotices.setEnabled(false)
        PhoneNotices.add(notice(1, CHAT, "Alice"))
        assertFalse(PhoneNotices.wanted())
        assertEquals(emptyList<String>(), shown)
        assertEquals(0, PhoneNotices.logSize())
        assertEquals(listOf(CHAT), PhoneNotices.apps.value.map { it.id })
    }

    @Test fun museReadsWhatWasKeptButNoMadeUpOne() {
        MuseReadGate.setAlways(MuseReads.NOTICES, true)
        PhoneNotices.add(notice(1, CHAT, "Alice"))
        PhoneNotices.sample(notice(2, NEWS, "Sample"))
        assertEquals(listOf("Sample", "Alice"), shown)
        assertEquals(listOf("Alice"), forMuse())
        // Gone from the phone's screen and from ours, it can still be asked about.
        PhoneNotices.remove(iPhoneNoticeId(1))
        assertEquals(listOf("Sample"), shown)
        assertEquals(listOf("Alice"), forMuse())
    }

    @Test fun nothingOfTheLastOwnerIsLeft() {
        PhoneNotices.add(notice(1, CHAT, "Alice"))
        PhoneNotices.setAppOn(CHAT, false)
        runBlocking { PhoneNotices.forgetOwner() }
        assertEquals(0, PhoneNotices.logSize())
        assertTrue(PhoneNotices.apps.value.isEmpty())
        // Turned off by the last owner, not by this one.
        PhoneNotices.add(notice(2, CHAT, "Dave"))
        assertEquals(1, PhoneNotices.logSize())
    }

    @Test fun musesMessageWaitsWhileTheConversationMayShowIt() {
        talk = emptyList()
        PhoneNotices.add(notice(1, MUSE, "Muse"))
        PhoneNotices.add(notice(2, CHAT, "Alice"))
        assertEquals(listOf("Alice"), shown)
        talk = null
        PhoneNotices.add(notice(3, MUSE, "Muse"))
        assertEquals(listOf("Muse", "Alice"), shown)
    }

    @Test fun aNoticeSentAgainReplacesItself() {
        PhoneNotices.add(notice(1, CHAT, "Alice"))
        PhoneNotices.add(notice(1, CHAT, "Alice (2)"))
        assertEquals(listOf("Alice (2)"), shown)
    }
}
