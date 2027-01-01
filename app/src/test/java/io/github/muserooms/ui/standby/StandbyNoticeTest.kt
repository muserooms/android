package io.github.muserooms.ui.standby

import io.github.muserooms.R
import io.github.muserooms.muse.protocol.AvatarAssets
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.state.CallFace
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.PhoneCaller
import io.github.muserooms.state.Problem
import io.github.muserooms.ui.homeState
import io.github.muserooms.ui.standby.StandbyNotice.Icon
import io.github.muserooms.ui.standby.StandbyNotice.Kind
import io.github.muserooms.ui.standby.StandbyNotice.Tap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StandbyNoticeTest {
    private fun notice(st: MuseRoomsUiState = homeState, facts: NoticeFacts = NoticeFacts()) = StandbyNotice.of(st, facts) { "text $it" }
    private fun words(id: Int) = "text $id"

    private val phoneAway = homeState.copy(phoneRequired = true, phoneName = "Phone", phoneConnected = false)
    private val warning = homeState.copy(problem = Problem(Problem.Kind.OTHER, "Trouble"))
    private val playing = NoticeFacts(track = "Song  ·  Singer")

    @Test
    fun `a home screen with all well says nothing`() = assertEquals("", notice().text)

    @Test
    fun `the track comes before a newer version, and a tap opens each`() {
        val both = notice(facts = playing.copy(update = "0.9.0 is here"))
        assertEquals(Triple("Song  ·  Singer", Icon.TRACK, Tap.PLAYER), Triple(both.text, both.icon, both.tap))
        val update = notice(facts = NoticeFacts(update = "0.9.0 is here"))
        assertEquals(Triple("0.9.0 is here", Icon.UPDATE, Tap.UPDATE), Triple(update.text, update.icon, update.tap))
    }

    /** The card lies over the line and lets it show through. */
    @Test
    fun `beside the card of a call the line says nothing`() = assertEquals("", notice(facts = playing.copy(update = "0.9.0 is here", callCard = true)).text)

    @Test
    fun `a short outage is not put in words, a long one says what is missing`() {
        assertEquals("", notice(warning).text)
        val long = NoticeFacts(outage = true)
        assertEquals(words(R.string.standby_no_link), notice(warning, long).text)
        val wifi = warning.copy(problem = Problem(Problem.Kind.NO_WIFI, words(R.string.error_wifi_disconnected)))
        assertEquals(words(R.string.standby_no_wifi), notice(wifi, long).text)
        assertEquals(Tap.RECONNECT, notice(wifi, long).tap)
        val silent = homeState.copy(linkConnected = false, vmUnreachable = true)
        assertEquals(words(R.string.standby_open_muse) to Tap.RECONNECT, notice(silent, long).let { it.text to it.tap })
        assertNull("without an avatar no microphone either", notice(silent.copy(avatarAssets = AvatarAssets()), long).icon)
        assertEquals("no Wi-Fi comes first", words(R.string.standby_no_wifi), notice(silent.copy(problem = wifi.problem), long).text)
    }

    @Test
    fun `the Wi-Fi settings are a long press away only in a network warning`() {
        assertTrue(notice(warning, NoticeFacts(outage = true)).wifiOnHold)
        assertFalse(notice(phoneAway).wifiOnHold)
    }

    @Test
    fun `a pairing Muse no longer knows leads back to pairing`() {
        val lost = homeState.copy(problem = Problem(Problem.Kind.PAIR_AGAIN, ""))
        assertEquals(words(R.string.standby_action_repair) to Tap.PAIR_AGAIN, notice(lost, playing).let { it.text to it.tap })
        assertEquals("Pair once more", notice(lost.copy(problem = Problem(Problem.Kind.PAIR_AGAIN, "Pair once more"))).text)
    }

    @Test
    fun `a call has the whole screen`() {
        val ringing = CallFace.Ringing(PhoneCaller("Hanako"), canAnswer = true)
        for (st in listOf(homeState, phoneAway, homeState.copy(problem = Problem(Problem.Kind.PAIR_AGAIN, "")))) {
            assertEquals("", notice(st.copy(callFace = ringing), playing).text)
            assertEquals("Muse's own call too", "", notice(st.copy(museCalling = true), playing).text)
        }
    }

    @Test
    fun `the hints about Muse's room and avatar step aside for the talk card`() {
        assertEquals(Kind.AVATAR_ON_ITS_WAY, notice(facts = NoticeFacts(avatarWaited = true, roomless = true)).kind)
        assertEquals(Kind.NO_ROOM, notice(facts = NoticeFacts(roomless = true)).kind)
        assertEquals(Kind.WAKE_WORD, notice(facts = NoticeFacts(wakeUnreadable = true)).kind)
        val hints = NoticeFacts(avatarWaited = true, roomless = true, wakeUnreadable = true, track = "Song", update = "New", talkCard = true)
        assertEquals("", notice(facts = hints).text)
        val bare = homeState.copy(avatarAssets = AvatarAssets())
        assertEquals("without an avatar too", "", notice(bare, hints).text)
        assertEquals("one that matters stays", Kind.PHONE_AWAY, notice(phoneAway, hints).kind)
    }

    @Test
    fun `only what the owner must see keeps the widgets away`() {
        val quiet = listOf(notice(), notice(facts = playing), notice(facts = NoticeFacts(update = "New")),
            notice(facts = NoticeFacts(wakeUnreadable = true)), notice(facts = NoticeFacts(roomless = true)),
            notice(facts = NoticeFacts(avatarWaited = true)))
        assertEquals(emptyList<Kind>(), quiet.filter { it.real }.map { it.kind })
        val loud = listOf(notice(phoneAway), notice(warning, NoticeFacts(outage = true)),
            notice(homeState.copy(problem = Problem(Problem.Kind.PAIR_AGAIN, ""))), notice(homeState.copy(avatarAssets = AvatarAssets())))
        assertEquals(emptyList<Kind>(), loud.filterNot { it.real }.map { it.kind })
    }

    @Test
    fun `without an avatar it invites to talk, and with the mic off a tap shows the button`() {
        val bare = homeState.copy(avatarAssets = AvatarAssets())
        assertEquals(StandbyNotice(Kind.TAP_TO_TALK, words(R.string.standby_action_tap_to_talk), calm = false, Icon.MIC, Tap.TALK, wifiOnHold = false),
            notice(bare))
        val unreadable = notice(bare, NoticeFacts(wakeUnreadable = true))
        assertEquals("no dark icon on the dark line", Kind.WAKE_WORD to null, unreadable.kind to unreadable.icon)
        val muted = notice(bare.copy(hardwareMicMuted = true))
        assertEquals(Triple(true, null, Tap.MIC_HINT), Triple(muted.calm, muted.icon, muted.tap))
    }

    @Test
    fun `beside a widget the notice stands in the middle of the free side`() {
        val geo = ScreenGeometry.ECHO_SHOW_5
        /** Where a centred view stands in a FrameLayout: a margin moves it by its whole width. */
        fun middle(outward: Float?) = noticeMargins(geo, outward).let { (l, r) -> geo.designW / 2 + l - r }
        assertEquals(geo.designW / 2, middle(null))
        assertEquals(geo.rightPaneX + geo.paneW / 2, middle(-1f))
        assertEquals(geo.leftPaneX + geo.paneW / 2, middle(1f))
    }
}

class LinkOutageTest {
    private val looks = mutableListOf<Long?>()
    private val outage = LinkOutage { looks += it }
    private val down = homeState.copy(linkConnected = false)

    @Test
    fun `it is told of after two minutes, at the look it asked for`() {
        assertFalse(outage.long(down, 1_000))
        val again = 1_000 + looks.single()!!
        assertFalse(outage.long(down, 60_000))
        assertTrue(outage.long(down, again))
        assertEquals("one look is enough", 1, looks.size)
    }

    @Test
    fun `the next outage counts from its own start`() {
        outage.long(down, 1_000)
        // The link came back while another screen showed.
        outage.follow(homeState)
        assertFalse(outage.long(down, 500_000))
    }

    @Test
    fun `a VM that does not answer is one too, a needed pairing is not`() {
        val silent = down.copy(vmUnreachable = true)
        assertFalse(outage.long(silent, 1_000))
        assertTrue(outage.long(silent, 121_000))
        val lost = down.copy(problem = Problem(Problem.Kind.PAIR_AGAIN, ""))
        assertFalse(outage.long(lost, 200_000))
        assertFalse(outage.long(lost, 900_000))
    }
}
