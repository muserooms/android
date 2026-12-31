package io.github.muserooms.phone.recording

import io.github.muserooms.FakeContext
import io.github.muserooms.FakePrefs
import io.github.muserooms.assertRefused
import io.github.muserooms.link.closedSession
import io.github.muserooms.state.MuseRoomsUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PhoneRecordingsTest {
    @get:Rule val temp = TemporaryFolder()
    private val prefs = FakePrefs()
    private var state = MutableStateFlow(MuseRoomsUiState())
    private var takesCalls = true

    private fun appStarts(): PhoneRecordings {
        state = MutableStateFlow(MuseRoomsUiState())
        return PhoneRecordings(CoroutineScope(Dispatchers.Unconfined), state, { prefs }, { FakeContext(temp.root) }, { takesCalls }, {}).also { it.restore() }
    }

    @Test fun nothingIsRecordedUntilTheOwnerTurnsItOnAndThatIsKept() {
        val recordings = appStarts()
        assertFalse(state.value.recordCalls)
        recordings.setAll(true)
        assertTrue(state.value.recordCalls)
        appStarts().setAll(false)
        assertFalse(state.value.recordCalls)
        appStarts()
        assertFalse(state.value.recordCalls)
    }

    @Test fun theOwnersYesSurvivesARestart() {
        appStarts().setAll(true)
        appStarts()
        assertTrue(state.value.recordCalls)
    }

    @Test fun anEchoShowWithoutPhoneCallsHasNoRecordingToSend() {
        takesCalls = false
        assertRefused("unavailable") { runBlocking { appStarts().send(closedSession(), 1) } }
    }

    /** The file with the owner's chats is damaged: the main chat is not what they chose. */
    @Test fun whileTheChosenChatIsUnknownNothingIsSent() {
        val recordings = appStarts()
        state.value = MuseRoomsUiState(chats = null)
        assertRefused("unavailable") { runBlocking { recordings.send(closedSession(), 1) } }
    }
}
