package io.github.muserooms.notice

import android.os.Looper
import io.github.muserooms.notice.iphone.PhoneNotice
import io.github.muserooms.notice.iphone.iPhoneNoticeId
import io.github.muserooms.notice.iphone.toNotice
import java.time.Duration
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** A message of Muse comes twice while she talks: in the conversation, and as the iPhone's notification. It shows once. */
@RunWith(RobolectricTestRunner::class)
class ConversationNoticesTest {
    private val museLines = PhoneNotices::class.java.getDeclaredField("museLines").apply { isAccessible = true }
    private val before = museLines.get(PhoneNotices)
    private val main = shadowOf(Looper.getMainLooper())
    private var talk: List<String>? = emptyList()
    private val shown get() = PhoneNotices.shown.value.map { it.id.key.toInt() }

    @Before
    fun inAConversation() = museLines.set(PhoneNotices, { talk } as () -> List<String>?)

    @After
    fun forget() {
        museLines.set(PhoneNotices, before)
        PhoneNotices.setRinging(false)
        PhoneNotices.gone(NoticeSource.IPHONE)
        main.idle()
        runBlocking { PhoneNotices.forgetOwner() }
    }

    private fun fromMuse(uid: Int, text: String) = PhoneNotices.add(PhoneNotice(uid, "com.facebook.hatch", "Muse", "Muse", text, text).toNotice())
    private fun pass(ms: Long) = main.idleFor(Duration.ofMillis(ms))

    @Test
    fun `one the conversation shows meanwhile never comes up`() {
        fromMuse(1, "The train leaves at ten past eight")
        talk = listOf("The train leaves at ten past eight.")
        pass(20_000)
        assertTrue(shown.isEmpty())
    }

    @Test
    fun `one the conversation does not show comes up after a wait, and goes by itself`() {
        fromMuse(1, "The train leaves at ten past eight")
        talk = listOf("It rains in the evening.")
        pass(5_900)
        assertTrue(shown.isEmpty())
        pass(200)
        assertEquals(listOf(1), shown)
        pass(ShownNotices.SHOW_MS)
        assertTrue(shown.isEmpty())
    }

    @Test
    fun `one that is up goes when the conversation shows the same, and the others stay`() {
        talk = null
        fromMuse(1, "The train leaves at ten past eight")
        fromMuse(2, "Your parcel is at the door")
        talk = listOf("The train leaves at ten past eight.")
        PhoneNotices.dropShownInConversation()
        main.idle()
        assertEquals(listOf(2), shown)
    }

    /** Read on the phone in the meantime. */
    @Test
    fun `one the phone takes back while it waits does not come up`() {
        fromMuse(1, "The train leaves at ten past eight")
        PhoneNotices.remove(iPhoneNoticeId(1))
        pass(20_000)
        assertTrue(shown.isEmpty())
    }

    /** The calling app's own notification comes just before the ring; the call has the screen. */
    @Test
    fun `when the phone rings the newest goes, an older one stays, and none comes up beside the call`() {
        talk = null
        fromMuse(1, "The train leaves at ten past eight")
        pass(5_000)
        fromMuse(2, "Incoming call")
        pass(1_000)
        PhoneNotices.setRinging(true)
        main.idle()
        assertEquals(listOf(1), shown)
        fromMuse(3, "Your parcel is at the door")
        assertEquals(listOf(1), shown)
        PhoneNotices.setRinging(false)
        main.idle()
        fromMuse(4, "It rains in the evening")
        assertEquals(listOf(4, 1), shown)
    }
}
