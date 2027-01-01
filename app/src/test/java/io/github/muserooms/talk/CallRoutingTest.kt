package io.github.muserooms.talk

import android.content.Intent
import io.github.muserooms.base.CallDiagnostics
import io.github.muserooms.base.EndReason
import io.github.muserooms.muse.wakeword.PreRollFrameBuffer
import io.github.muserooms.service.AdminCommandReceiver
import io.github.muserooms.service.MuseRoomsRuntime
import io.github.muserooms.state.MuseRoomsUiState
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class CallRoutingTest {
    @Test fun threadIsScopedToOneAdminCallAndAnInvalidExtraCannotDialTheMainChat() {
        fun intent(hasThread: Boolean, value: String?) = object : Intent() {
            override fun hasExtra(name: String?) = name == "thread_id" && hasThread
            override fun getStringExtra(name: String?) = value.takeIf { name == "thread_id" }
        }
        val starts = mutableListOf<String?>()
        fun dial(thread: String?) = starts.add(thread)

        assertTrue(AdminCommandReceiver.startCall(intent(true, "side-A"), ::dial))
        assertFalse(AdminCommandReceiver.startCall(intent(true, null), ::dial))
        assertFalse(AdminCommandReceiver.startCall(intent(true, "  "), ::dial))
        assertTrue(AdminCommandReceiver.startCall(intent(false, null), ::dial))
        assertTrue(AdminCommandReceiver.startCall(intent(true, "side-B"), ::dial))
        assertEquals(listOf("side-A", null, "side-B"), starts)
    }

    @Test fun callsUseOnlyTheSharedSilenceTimerAndKeepTheCaptureBacklog() = runBlocking {
        val buffer = PreRollFrameBuffer()
        buffer.pushFrame(byteArrayOf(4, 5), 0)
        buffer.startCapture(includePreRoll = false)
        val wake = CallInput(buffer, kotlinx.coroutines.channels.Channel()) { true }
        assertTrue(wake.realtime)
        assertNull(wake.wakePreRollBytes)
        assertEquals(0, wake.backlogBytes())
        val pcm = byteArrayOf(1, 2)
        buffer.pushFrame(pcm, 1)
        assertEquals(pcm.size, wake.backlogBytes())
        assertArrayEquals(pcm, wake.nextFrame())
        assertEquals(0, wake.backlogBytes())
        assertNull(CallInput(buffer, kotlinx.coroutines.channels.Channel()) { false }.nextFrame())
    }

    @Test fun commandDiagnosticsExcludeArbitraryNamesAndValues() {
        assertNull(CallDiagnostics.message("private.name", "received"))
        assertEquals("chat.create other", CallDiagnostics.message("chat.create", "private detail"))
        assertEquals("chat.switch invalid_params", CallDiagnostics.message("chat.switch", "invalid_params"))
        assertEquals("widget.save not_found", CallDiagnostics.message("widget.save", "not_found"))
        assertEquals("widget.show other", CallDiagnostics.message("widget.show", "no widget named private"))
        assertNull(CallDiagnostics.message("widget.my private name", "ok"))
        for (reason in EndReason.entries) assertEquals("call ${reason.code}", CallDiagnostics.message("call", reason.code))
        assertEquals("a reason the app does not know yet", EndReason.REMOTE_END, EndReason.of("something new"))
        assertEquals(EndReason.IDLE_TIMEOUT, EndReason.of("idle_timeout"))
        assertEquals("audio.set_volume started", CallDiagnostics.message("audio.set_volume", "started"))
    }

    @Test fun cleanupIsBoundToBothOwnerAndVmAndPreservesTheOriginalThreadBody() {
        val runtime = MuseRoomsRuntime
        val body = """{"call_id":"example","thread_id":"side-A"}""".encodeToByteArray()
        runtime.attachStoreForTest(null, initialState = MuseRoomsUiState(pairedOwnerKey = "owner"))
        try {
            runtime.enqueuePendingEndCall("owner", "one", "example", body, autoFlush = false)
            assertTrue(runtime.pendingEndCallsFor("owner", "two").isEmpty())
            assertTrue(runtime.pendingEndCallsFor("other", "one").isEmpty())
            assertArrayEquals(body, runtime.pendingEndCallsFor("owner", "one").single().bodyBytes)
            assertFalse(runtime.state.value.wakeListeningActive)
            assertTrue(runtime.state.value.errorMessage.isNotBlank())
            runtime.enqueuePendingEndCall("new-owner", "one", "new", byteArrayOf(), autoFlush = false)
            assertTrue(runtime.pendingEndCallsFor("owner", "one").isEmpty())
        } finally {
            runtime.attachStoreForTest(null, initialState = MuseRoomsUiState())
        }
    }
}
