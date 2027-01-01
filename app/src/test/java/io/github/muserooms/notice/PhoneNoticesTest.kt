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
        /** The notices are written in the background: the folders stay until the end. */
        val folders: File = Files.createTempDirectory("notices").toFile().also { all ->
            java.lang.Runtime.getRuntime().addShutdownHook(Thread { all.deleteRecursively() })
        }
    }

    /** Of this test alone: what another one still writes does not get in its way. */
    private val app = FakeContext(Files.createTempDirectory(folders.toPath(), "one").toFile()).also { ctx ->
        // With an icon there, none is asked for over the network.
        for (id in listOf(CHAT, NEWS, MUSE)) File(ctx.filesDir, "app_icons/$id.png").apply { parentFile!!.mkdirs(); writeText("") }
    }

    /** What Muse says in the conversation; null with none open. */
    private var talk: List<String>? = null
    private val notices = PhoneNotices({ app }) { talk }
    private val shown get() = notices.shown.value.map { it.title }

    @Before fun start() = notices.start()

    private val gate = MuseReadGate()

    private fun notice(uid: Int, app: String, title: String) = PhoneNotice(uid, app, app.substringAfterLast('.'), title, "Hello", "Hello\nthere").toNotice()

    private fun forMuse() = runBlocking { notices.listForMuse(gate, 10) }.getJSONArray("items").let { a -> (0 until a.length()).map { a.getJSONObject(it).getString("title") } }

    @Test fun anAppTurnedOffIsNeitherShownNorKept() {
        notices.add(notice(1, CHAT, "Alice"))
        notices.add(notice(2, NEWS, "Rain"))
        notices.setAppOn(CHAT, false)
        notices.add(notice(3, CHAT, "Bob"))
        assertEquals(listOf("Rain", "Alice"), shown)
        assertEquals(2, notices.logSize())
        // Still in the list, to turn on again.
        assertEquals(mapOf("chat" to false, "news" to true), notices.apps.value.associate { it.name to it.on })
        notices.setAppOn(CHAT, true)
        notices.add(notice(4, CHAT, "Carol"))
        assertEquals("Carol", shown.first())
    }

    @Test fun allTurnedOffKeepsNothingButStillLearnsTheApps() {
        notices.setEnabled(false)
        notices.add(notice(1, CHAT, "Alice"))
        assertFalse(notices.wanted())
        assertEquals(emptyList<String>(), shown)
        assertEquals(0, notices.logSize())
        assertEquals(listOf(CHAT), notices.apps.value.map { it.id })
    }

    @Test fun museReadsWhatWasKeptButNoMadeUpOne() {
        gate.setAlways(MuseReads.NOTICES, true)
        notices.add(notice(1, CHAT, "Alice"))
        notices.sample(notice(2, NEWS, "Sample"))
        assertEquals(listOf("Sample", "Alice"), shown)
        assertEquals(listOf("Alice"), forMuse())
        // Gone from the phone's screen and from ours, it can still be asked about.
        notices.remove(iPhoneNoticeId(1))
        assertEquals(listOf("Sample"), shown)
        assertEquals(listOf("Alice"), forMuse())
    }

    @Test fun nothingOfTheLastOwnerIsLeft() {
        notices.add(notice(1, CHAT, "Alice"))
        notices.setAppOn(CHAT, false)
        runBlocking { notices.forgetOwner() }
        assertEquals(0, notices.logSize())
        assertTrue(notices.apps.value.isEmpty())
        // Turned off by the last owner, not by this one.
        notices.add(notice(2, CHAT, "Dave"))
        assertEquals(1, notices.logSize())
    }

    @Test fun musesMessageWaitsWhileTheConversationMayShowIt() {
        talk = emptyList()
        notices.add(notice(1, MUSE, "Muse"))
        notices.add(notice(2, CHAT, "Alice"))
        assertEquals(listOf("Alice"), shown)
        talk = null
        notices.add(notice(3, MUSE, "Muse"))
        assertEquals(listOf("Muse", "Alice"), shown)
    }

    @Test fun aNoticeSentAgainReplacesItself() {
        notices.add(notice(1, CHAT, "Alice"))
        notices.add(notice(1, CHAT, "Alice (2)"))
        assertEquals(listOf("Alice (2)"), shown)
    }
}
