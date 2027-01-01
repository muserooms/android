package io.github.muserooms.ui.settings

import io.github.muserooms.FakeControls
import io.github.muserooms.R
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.MuseReads
import io.github.muserooms.notice.NoticeLog
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.common.MuseCards
import io.github.muserooms.ui.homeState
import io.github.muserooms.ui.looksLike
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class MuseAccessCardTest {
    private val screen = OnScreen()
    private val notices = PhoneNotices({ screen.activity }) { null }
    private val card = MuseAccessCard(screen.activity, MuseCards(screen.activity, screen.geo.scale) {}, FakeControls(homeState), notices)

    @After
    fun done() = MuseReadGate.forgetOwner()

    @Test
    fun `what was allowed from now on can be taken back, each by itself`() {
        MuseReadGate.setAlways(MuseReads.LIGHT, true)
        card.show(); screen.settle()
        assertEquals(1, screen.texts().count { it == "今後も許可" })
        screen.dialog!!.looksLike("muse-access")
        screen.tap("取り消す")
        assertFalse(MuseReads.LIGHT in MuseReadGate.always.value)
        assertEquals(0, screen.texts().count { it == "今後も許可" })
        assertFalse("nothing left to take back", "取り消す" in screen.texts())
    }

    /** What is gone cannot come back: the button asks once more. */
    @Test
    fun `the notices kept for Muse are deleted at the second press`() {
        notices.keep(NoticeLog.Entry(System.currentTimeMillis(), false, "org.example.chat", "Chat", "Hanako", "Hello"))
        val kept = notices.logSize()
        card.show(); screen.settle()
        val delete = screen.activity.getString(R.string.dialog_muse_access_forget)
        assertEquals(1, kept)
        screen.tap(delete)
        assertEquals("not yet", 1, notices.logSize())
        screen.tap(screen.activity.getString(R.string.dialog_muse_access_forget_confirm))
        assertEquals(0, notices.logSize())
    }

    /** They are only there on an Echo Show set up to take the phone's calls. */
    @Test
    fun `without the phone's calls there is nothing about contacts or recordings`() {
        card.show(); screen.settle()
        assertFalse(screen.texts().toString(), screen.texts().any { it == "連絡先" || it == "通話の録音" })
    }
}
