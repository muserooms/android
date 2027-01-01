package io.github.muserooms.notice

import android.os.Looper
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.runBlocking
import org.junit.After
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
        /** What Muse says in the conversation; null with none open. The app takes the first function only. */
        var talk: List<String>? = null
    }

    private val shown get() = PhoneNotices.shown.value.map { it.title }

    @Before fun start() {
        val app = RuntimeEnvironment.getApplication()
        // With an icon there, none is asked for over the network.
        for (id in listOf(CHAT, NEWS, MUSE)) File(app.filesDir, "app_icons/$id.png").apply { parentFile!!.mkdirs(); writeText("") }
        PhoneNotices.initialize(app) { talk }
    }

    @After fun end() {
        talk = null
        PhoneNotices.setRinging(false)
        PhoneNotices.clear()
        pass(20_000)
        runBlocking { PhoneNotices.forgetOwner() }
    }

    private fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)
    private fun comes(uid: Int, title: String, app: String = CHAT, body: String = "Hello") =
        PhoneNotices.add(PhoneNotice(uid, app, app.substringAfterLast('.'), title, body, body))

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
        PhoneNotices.setRinging(true)
        pass(100)
        assertEquals(listOf("Alice"), shown)
        comes(3, "Carol")
        assertEquals(listOf("Alice"), shown)
        assertEquals("kept all the same", 3, PhoneNotices.logSize())
        PhoneNotices.setRinging(false)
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
        assertEquals(listOf("The dentist moved your appointment"), PhoneNotices.shown.value.map { it.body })
    }

    @Test fun aCardGoesOnceTheConversationShowsTheSame() {
        comes(1, "Muse", MUSE, "Your parcel arrives tomorrow morning")
        comes(2, "Alice", CHAT, "Your parcel arrives tomorrow morning")
        talk = listOf("Your parcel arrives tomorrow morning.")
        PhoneNotices.dropShownInConversation()
        pass(0)
        assertEquals("only Muse's own", listOf("Alice"), shown)
    }

    /** Read on the phone while it waited: it is not news any more. */
    @Test fun aWaitingMessageThePhoneClearsIsNotShown() {
        talk = emptyList()
        comes(1, "Muse", MUSE, "The dentist moved your appointment")
        PhoneNotices.remove(1)
        pass(10_000)
        assertEquals(emptyList<String>(), shown)
    }

    @Test fun whenThePhoneLeavesNothingOfItStaysOrComesLater() {
        talk = emptyList()
        comes(1, "Alice")
        comes(2, "Muse", MUSE, "The dentist moved your appointment")
        PhoneNotices.clear()
        pass(0)
        assertEquals(emptyList<String>(), shown)
        pass(10_000)
        assertEquals(emptyList<String>(), shown)
    }

    @Test fun turningAnAppOffTakesItsCardsAway() {
        comes(1, "Alice")
        comes(2, "Rain", NEWS)
        PhoneNotices.setAppOn(CHAT, false)
        pass(0)
        assertEquals(listOf("Rain"), shown)
    }

    /** The settings say how to share until the iPhone did; the next owner's iPhone has not. */
    @Test fun thatTheIphoneSharesIsTheOwnersToo() {
        assertFalse(PhoneNotices.everShared())
        repeat(2) { PhoneNotices.markShared() }
        assertTrue(PhoneNotices.everShared())
        runBlocking { PhoneNotices.forgetOwner() }
        assertFalse(PhoneNotices.everShared())
    }
}
