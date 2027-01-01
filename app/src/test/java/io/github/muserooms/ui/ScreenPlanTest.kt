package io.github.muserooms.ui

import io.github.muserooms.muse.protocol.AvatarAssets
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.Problem
import io.github.muserooms.state.ScreenStage
import io.github.muserooms.ui.MuseStand.BESIDE_CARD
import io.github.muserooms.ui.MuseStand.BESIDE_LEFT_WIDGET
import io.github.muserooms.ui.MuseStand.BESIDE_RIGHT_WIDGET
import io.github.muserooms.ui.MuseStand.MIDDLE
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreenPlanTest {
    private val listening = talking(CallPhase.LISTENING)
    private val clip = File("sleep.mp4")

    /** The layers that show, from the bottom to the top. */
    private fun ScreenPlan.layers() = listOfNotNull("room".takeIf { room }, "home".takeIf { home }, "conversation".takeIf { conversation },
        "setup".takeIf { setup }, "page".takeIf { page }, "mark".takeIf { mark }, "settings".takeIf { settings })

    private fun plan(st: MuseRoomsUiState, callOpen: Boolean = false) = ScreenPlan(st, callOpen)

    @Test
    fun `the home screen, and a call that has nothing to show yet`() {
        assertEquals(listOf("room", "home", "mark"), plan(homeState).layers())
        assertEquals(listOf("room", "home", "mark"), plan(listening).layers())
        assertEquals(listOf("room", "conversation", "mark"), plan(listening, callOpen = true).layers())
    }

    @Test
    fun `a conversation that begins takes the settings away`() {
        val begins = ScreenPlan(listening, callOpen = true, stageChanged = true, settingsOpen = true)
        assertEquals(listOf("room", "conversation", "mark"), begins.layers())
        assertTrue("the room moves again", begins.roomPlays)
    }

    @Test
    fun `settings stay over the home screen, and the room under them pauses`() {
        val open = ScreenPlan(homeState, callOpen = false, stageChanged = true, settingsOpen = true)
        assertEquals("settings", open.layers().last())
        assertFalse(open.roomPlays)
    }

    @Test
    fun `a page covers the room, not the setup`() {
        val page = ScreenPlan(homeState, callOpen = false, pageOpen = true)
        assertTrue(page.page && !page.mark && !page.roomPlays)
        assertEquals(listOf("setup"), ScreenPlan(homeState.copy(isPaired = false), false, pageOpen = true).layers())
    }

    @Test
    fun `at rest the clock goes and the screen is dark, but never in a conversation`() {
        val resting = plan(homeState.copy(resting = true))
        assertTrue(resting.low && resting.resting && resting.roomPlays)
        assertFalse(resting.home)
        val talk = plan(listening.copy(resting = true))
        assertFalse(talk.low || talk.resting)
    }

    @Test
    fun `a VM that does not answer leaves the home screen as it is`() {
        val st = homeState.copy(vmUnreachable = true, linkConnected = false)
        assertEquals(plan(homeState).layers(), plan(st).layers())
        assertTrue(plan(st).home)
    }

    @Test
    fun `Muse's own sleeping clip plays only at rest`() {
        assertEquals(clip, ScreenPlan(homeState.copy(resting = true), callOpen = false) { clip }.sleepClip)
        assertNull(ScreenPlan(homeState, callOpen = false) { clip }.sleepClip)
    }

    @Test
    fun `live video has the decoder to itself`() {
        val video = plan(listening.copy(talkHasVideo = true), callOpen = true)
        assertTrue(video.conversation && video.liveVideo)
        assertFalse(video.roomPlays || video.captions)
        assertTrue(video.videoInView)
    }

    /** The room stands still meanwhile, so the video has to stay: otherwise nothing on the screen moves. */
    @Test
    fun `live video stays beside the card that asks whether to call someone`() {
        val asks = ScreenPlan(listening.copy(talkHasVideo = true), callOpen = false, callAsked = true)
        assertTrue(asks.videoInView)
        assertFalse(asks.home || asks.conversation)
        assertTrue("the card has its place without the home screen", asks.callCard)
        assertTrue("without video the home screen is there", ScreenPlan(listening, callOpen = false, callAsked = true).home)
    }

    /** Whatever else shows: where it is missing nobody can say yes, or hang up. */
    @Test
    fun `the call card keeps its place but at rest and in the setup`() {
        for (video in listOf(false, true)) for (open in listOf(false, true)) for (asked in listOf(false, true))
            assertTrue(ScreenPlan(listening.copy(talkHasVideo = video), callOpen = open, callAsked = asked).callCard)
        assertTrue(plan(homeState).callCard)
        assertFalse(plan(homeState.copy(resting = true)).callCard)
        assertFalse(plan(homeState.copy(isPaired = false)).callCard)
    }

    @Test
    fun `hanging up is offered from the start of a conversation, not over a call's own card`() {
        assertTrue(plan(listening).canHangUp)
        assertFalse(plan(homeState).canHangUp)
        assertFalse(plan(listening.copy(museCalling = true)).canHangUp)
        assertFalse(plan(listening.copy(phoneHeld = true)).canHangUp)
        assertFalse(ScreenPlan(listening, callOpen = false, callAsked = true).canHangUp)
    }

    @Test
    fun `Muse stands clear of what is on the screen`() {
        fun stand(plan: ScreenPlan, card: Boolean = false, widget: Boolean? = null, notices: Boolean? = null) = MuseStand.of(plan, card, widget, notices)
        val home = plan(homeState)
        assertEquals(MIDDLE, stand(home))
        assertEquals(BESIDE_LEFT_WIDGET, stand(home, widget = false))
        assertEquals(BESIDE_RIGHT_WIDGET, stand(home, widget = true))
        assertEquals("the widget decides, not the notices", BESIDE_LEFT_WIDGET, stand(home, widget = false, notices = true))
        assertEquals(BESIDE_RIGHT_WIDGET, stand(home, notices = true))
        assertEquals(BESIDE_CARD, stand(home, card = true, widget = false))
        assertEquals(BESIDE_CARD, stand(plan(listening, callOpen = true), widget = false))
        assertEquals("alone at rest", MIDDLE, stand(plan(homeState.copy(resting = true)), card = true, widget = true, notices = true))
    }

    @Test
    fun `notices stay off the settings, a page and a card, but show in a conversation`() {
        fun shows(stage: ScreenStage, busy: Boolean = false, settings: Boolean = false, page: Boolean = false) =
            noticesAllowed(stage, busy, settings, page)
        assertTrue(shows(ScreenStage.STANDBY))
        assertTrue(shows(ScreenStage.CALL, busy = true))
        assertFalse(shows(ScreenStage.STANDBY, busy = true))
        assertFalse(shows(ScreenStage.STANDBY, settings = true))
        assertFalse(shows(ScreenStage.CALL, page = true))
        assertFalse(shows(ScreenStage.SETUP))
    }

    @Test
    fun `without a room Muse stands alone in the middle`() {
        fun alone(st: MuseRoomsUiState = homeState, scene: Boolean = false, widget: Boolean = false) = museAlone(plan(st), st, scene, widget)
        assertTrue(alone())
        assertTrue("the ring while the avatar loads", alone(homeState.copy(avatarAssets = AvatarAssets(), avatarLoading = true)))
        assertFalse(alone(homeState.copy(avatarAssets = AvatarAssets())))
        assertFalse(alone(scene = true))
        assertFalse(alone(widget = true))
        assertFalse(alone(homeState.copy(problem = Problem(Problem.Kind.OTHER, ""))))
    }

    @Test
    fun `an avatar with one clip uses it all through a call`() {
        val one = AvatarAssets(idleClip = File("idle"))
        val all = AvatarAssets(idleClip = File("idle"), wakingClip = File("waking"), workingClip = File("working"))
        assertEquals(setOf(File("idle")), CallPhase.values().map { avatarClip(it, one) }.toSet())
        assertEquals(File("waking"), avatarClip(CallPhase.WAKING_VM, all))
        assertEquals(File("working"), avatarClip(CallPhase.THINKING, all))
        assertEquals(File("idle"), avatarClip(CallPhase.SPEAKING, all))
    }
}
