package io.github.muserooms.notice

import android.os.Looper
import io.github.muserooms.notice.iphone.PhoneNotice
import io.github.muserooms.notice.iphone.iPhoneNoticeId
import io.github.muserooms.notice.iphone.toNotice
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** When the iPhone's notices come onto the screen and go, with Android's clock in the hands of the test. */
@RunWith(RobolectricTestRunner::class)
class PhoneNoticesOnScreenTest {
    private companion object {
        const val CHAT = "com.example.chat"
        const val NEWS = "com.example.news"
        const val MUSE = "com.facebook.hatch"
    }

    /** What Muse says in the conversation; null with none open. */
    private var talk: List<String>? = null
    private val app = RuntimeEnvironment.getApplication()
    private val notices = PhoneNotices({ app }) { talk }
    private val shown get() = notices.shown.value.map { it.title }

    @Before fun start() {
        // With an icon there, none is asked for over the network.
        for (id in listOf(CHAT, NEWS, MUSE)) File(app.filesDir, "app_icons/$id.png").apply { parentFile!!.mkdirs(); writeText("") }
        notices.start()
    }

    private fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)
    private fun comes(uid: Int, title: String, app: String = CHAT, body: String = "Hello") =
        notices.add(PhoneNotice(uid, app, app.substringAfterLast('.'), title, body, body).toNotice())

    @Test fun eachGoesEightSecondsAfterItCame() {
        comes(1, "Alice")
        pass(5_000)
        comes(2, "Bob")
        pass(2_999)
        assertEquals(listOf("Bob", "Alice"), shown)
        pass(1)
        assertEquals(listOf("Bob"), shown)
        pass(5_000)
        assertEquals(emptyList<String>(), shown)
    }

    @Test fun oneThatComesAgainStaysEightSecondsMore() {
        comes(1, "Alice")
        pass(6_000)
        comes(1, "Alice (2)")
        pass(7_999)
        assertEquals(listOf("Alice (2)"), shown)
        pass(1)
        assertEquals(emptyList<String>(), shown)
    }

    /** The call has the screen. Its app's own notice comes just before the ring. */
    @Test fun aRingTakesWhatCameWithItAndKeepsTheRestAway() {
        comes(1, "Alice")
        pass(4_000)
        comes(2, "Call from Bob")
        notices.setRinging(true)
        pass(100)
        assertEquals(listOf("Alice"), shown)
        comes(3, "Carol")
        assertEquals(listOf("Alice"), shown)
        assertEquals("kept all the same", 3, notices.logSize())
        notices.setRinging(false)
        pass(100)
        comes(4, "Dave")
        assertEquals("Dave", shown.first())
        assertFalse("not shown late", "Carol" in shown)
    }

    /** The conversation shows the message itself: twice would be one too many. */
    @Test fun musesMessageShowsOnlyWhenTheConversationDoesNotHaveIt() {
        talk = emptyList()
        comes(1, "Muse", MUSE, "Your parcel arrives tomorrow morning")
        comes(2, "Muse", MUSE, "The dentist moved your appointment")
        talk = listOf("Your parcel arrives tomorrow morning.")
        pass(5_999)
        assertEquals(emptyList<String>(), shown)
        pass(1)
        assertEquals(listOf("The dentist moved your appointment"), notices.shown.value.map { it.body })
    }

    @Test fun aCardGoesOnceTheConversationShowsTheSame() {
        comes(1, "Muse", MUSE, "Your parcel arrives tomorrow morning")
        comes(2, "Alice", CHAT, "Your parcel arrives tomorrow morning")
        talk = listOf("Your parcel arrives tomorrow morning.")
        notices.dropShownInConversation()
        pass(0)
        assertEquals("only Muse's own", listOf("Alice"), shown)
    }

    /** Read on the phone while it waited: it is not news any more. */
    @Test fun aWaitingMessageThePhoneClearsIsNotShown() {
        talk = emptyList()
        comes(1, "Muse", MUSE, "The dentist moved your appointment")
        notices.remove(iPhoneNoticeId(1))
        pass(10_000)
        assertEquals(emptyList<String>(), shown)
    }

    @Test fun whenThePhoneLeavesNothingOfItStaysOrComesLater() {
        talk = emptyList()
        comes(1, "Alice")
        comes(2, "Muse", MUSE, "The dentist moved your appointment")
        notices.gone(NoticeSource.IPHONE)
        pass(0)
        assertEquals(emptyList<String>(), shown)
        pass(10_000)
        assertEquals(emptyList<String>(), shown)
    }

    @Test fun turningAnAppOffTakesItsCardsAway() {
        comes(1, "Alice")
        comes(2, "Rain", NEWS)
        notices.setAppOn(CHAT, false)
        pass(0)
        assertEquals(listOf("Rain"), shown)
    }

    /** The settings say how to share until the iPhone did; the next owner's iPhone has not. */
    @Test fun thatTheIphoneSharesIsTheOwnersToo() {
        assertFalse(notices.everShared())
        repeat(2) { notices.markShared() }
        assertTrue(notices.everShared())
        runBlocking { notices.forgetOwner() }
        assertFalse(notices.everShared())
    }

    private val other = NoticeSource("other")
    private fun comesFromElsewhere(key: String, title: String, app: String = CHAT) =
        notices.add(Notice(NoticeId(other, key), NoticeApp(other, app), "Chat", title, "Hello"))

    /** Two sources may number theirs alike, and the same app may be on both. */
    @Test fun anotherSourcesNoticesStandBesideTheIphones() {
        comes(1, "Alice")
        comesFromElsewhere("1", "Bob")
        assertEquals(listOf("Bob", "Alice"), shown)
        notices.remove(iPhoneNoticeId(1))
        assertEquals(listOf("Bob"), shown)
        comes(1, "Alice")
        notices.gone(NoticeSource.IPHONE)
        pass(0)
        assertEquals("only the iPhone went away", listOf("Bob"), shown)
    }

    @Test fun anAppIsTurnedOffForItsSourceOnly() {
        comes(1, "Alice")
        comesFromElsewhere("1", "Bob")
        notices.setAppOn(NoticeApp(other, CHAT).key, false)
        pass(0)
        assertEquals(listOf("Alice"), shown)
        comesFromElsewhere("2", "Carol")
        comes(2, "Dave")
        assertEquals(listOf("Dave", "Alice"), shown)
        assertEquals(mapOf(CHAT to true, "other/$CHAT" to false), notices.apps.value.associate { it.id to it.on })
    }

    @Test fun anAppsKeyLeadsBackToIt() {
        for (app in listOf(NoticeApp(NoticeSource.IPHONE, CHAT), NoticeApp(other, CHAT))) assertEquals(app, NoticeApp.of(app.key))
        assertEquals("as it was kept before there were sources", CHAT, NoticeApp(NoticeSource.IPHONE, CHAT).key)
    }
}
