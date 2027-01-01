package io.github.muserooms.admin

import io.github.muserooms.FakePrefs
import io.github.muserooms.base.AppTexts
import io.github.muserooms.base.EndReason
import io.github.muserooms.base.PreviewSamples
import io.github.muserooms.room.PinnedNotes
import io.github.muserooms.state.CallFace
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.PhoneCaller
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Samples for screenshots: "reset" leaves the screen as the owner had it. */
class UiPreviewTest {
    private val state = MutableStateFlow(MuseRoomsUiState(isPaired = true, pairedOwnerKey = "owner", museName = "Jolly"))
    private val notes = PinnedNotes { prefs }
    private val prefs = FakePrefs()
    private var hangups = 0
    private var shown = 0
    private var track: PreviewSamples? = null
    private val preview = UiPreview(CoroutineScope(SupervisorJob() + Dispatchers.Unconfined), state, AppTexts { null }, notes, { null },
        object : UiPreview.Room {
            override fun showMusic(samples: PreviewSamples?) { track = samples }
            override val phoneConnected = false
            override fun hangUp(reason: EndReason) { hangups++ }
            override fun showSaved() { shown++ }
        })

    @After fun stop() = preview.show("reset")

    @Test fun aTrackIsThereOnlyWhileItsSampleShows() {
        preview.show("now_playing")
        assertNotNull(track)
        preview.show("clock")
        assertNull(track)
    }

    @Test fun resetPutsTheRealThingsBack() {
        val before = state.value
        for (mode in listOf("clock", "clock", "video_call", "video_call", "conversation", "side_chat", "muse_unclear", "phone_ringing", "warning", "chat_gone", "call_failed", "setup2", "countdown", "pinned"))
            preview.show(mode)
        // As "now_playing" says it, without the phone being there.
        state.value = state.value.copy(phoneConnected = true)
        assertEquals("Muse", state.value.museName)
        assertTrue(state.value.museCalling)
        assertNotNull(state.value.callFace)
        preview.show("reset")
        assertEquals(before, state.value)
        assertEquals(1, hangups)
        assertEquals(1, shown)
    }

    @Test fun resetEndsTheOfflineSampleOnlyIfTheLinkWasThere() {
        for (was in listOf(true, false)) {
            state.value = state.value.copy(linkConnected = was)
            for (mode in listOf("offline", "unreachable")) {
                repeat(2) { preview.show(mode) }
                assertFalse(state.value.linkConnected)
                assertEquals(mode == "unreachable", state.value.vmUnreachable)
                preview.show("reset")
                assertEquals(was, state.value.linkConnected)
                assertFalse(state.value.vmUnreachable)
            }
        }
    }

    @Test fun aRealCallIsNotCoveredByASampleNorTakenAwayWithIt() {
        val real = CallFace.Ringing(PhoneCaller("Real caller"), canAnswer = true)
        preview.show("phone_calling")
        state.value = state.value.copy(callFace = real)
        preview.show("phone_talking")
        assertEquals(real, state.value.callFace)
        preview.show("reset")
        assertEquals(real, state.value.callFace)
    }

    @Test fun theSamplesOfACallFollowOneAnother() {
        preview.show("phone_ringing")
        assertTrue(state.value.callFace is CallFace.Ringing)
        preview.show("phone_talking")
        assertTrue(state.value.callFace is CallFace.Talking)
        preview.show("reset")
        assertNull(state.value.callFace)
    }

    @Test fun unpinShowsTheOwnersOwnNoteAgain() {
        notes.save("owner", "Dentist at 10")
        preview.show("pinned")
        assertFalse(state.value.pinnedNotice == "Dentist at 10")
        preview.show("unpin")
        assertEquals("Dentist at 10", state.value.pinnedNotice)
    }
}
