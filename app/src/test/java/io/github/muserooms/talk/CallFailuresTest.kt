package io.github.muserooms.talk

import io.github.muserooms.audio.WakeCallGuard
import io.github.muserooms.base.AppTexts
import io.github.muserooms.link.EndCallSender
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.muse.protocol.SavedPairing
import io.github.muserooms.state.CallFailure
import io.github.muserooms.state.ChatTargets
import io.github.muserooms.state.ErrorSeverity
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.Problem
import java.nio.file.Files
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A conversation that did not open is always explained, and a deleted chat only when Muse says so. */
class CallFailuresTest {
    private val dir = Files.createTempDirectory("failures").toFile()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val pairing = SavedPairing("access", "refresh", "device", "user", "", "", "", 0, "none", "gadget-123abc")
    private val state = MutableStateFlow(MuseRoomsUiState(isPaired = true, linkConnected = true, pairedOwnerKey = pairing.pairingId))
    private var inCall = false
    private var looks = 0
    private var look: suspend () -> Unit = {}
    private val failures = CallFailures(scope, state, { inCall },
        EndCallSender(scope, state, { null }, { null }, WakeCallGuard(), AppTexts { null }, {})) { looks++; look() }
    private val server = CallFailure(CallFailure.Why.SERVER, status = 500)
    private val listed = ChatTargets("Cooking", mapOf("Cooking" to "id", "Garden" to "id2"), "vm")

    private fun drop(name: String) { state.value = state.value.copy(chats = listed.without(setOf(name))) }

    private fun request(chats: ChatTargets = ChatTargets(), threadId: String? = null, answering: Boolean = false) =
        CallRequest(1L, pairing, GadgetStateStore(dir), threadId, chats, byWake = true, greeting = false, answering = answering, startedAt = 0L, video = false)

    @After fun clean() {
        scope.cancel()
        dir.deleteRecursively()
    }

    @Test fun anErrorInTheMainChatIsShownAsItIs() {
        failures.failed(request(), server)
        assertEquals(server, state.value.callFailure)
        assertEquals(0, looks)
    }

    @Test fun aDeletedChatIsNamed() {
        look = { drop("Cooking") }
        failures.failed(request(listed), server)
        assertEquals(CallFailure(CallFailure.Why.CHAT_GONE, chat = "Cooking"), state.value.callFailure)
    }

    @Test fun aChatThatIsStillThereIsNotBlamed() {
        state.value = state.value.copy(chats = listed)
        look = { drop("Garden") }
        failures.failed(request(listed), server)
        assertEquals(server, state.value.callFailure)
    }

    @Test fun aChatNamedByACommandOrATalkThatBrokeOffIsNotLookedUp() {
        failures.failed(request(listed, threadId = "other"), server)
        failures.failed(request(listed), CallFailure(CallFailure.Why.BROKEN_OFF))
        assertEquals(CallFailure.Why.BROKEN_OFF, state.value.callFailure?.why)
        assertEquals(0, looks)
    }

    @Test fun anotherConversationOrPairingMeanwhileKeepsTheCardAway() {
        val answer = CompletableDeferred<Unit>()
        look = { answer.await() }
        failures.failed(request(listed), server)
        inCall = true
        answer.complete(Unit)
        assertNull(state.value.callFailure)
        inCall = false
        state.value = state.value.copy(pairedOwnerKey = "next-owner")
        failures.failed(request(), server)
        assertNull(state.value.callFailure)
    }

    @Test fun musesOwnCallAndAHeldPhoneCallHaveTheirOwnCards() {
        failures.failed(request(answering = true), server)
        state.value = state.value.copy(phoneHeld = true)
        failures.failed(request(), server)
        assertNull(state.value.callFailure)
    }

    @Test fun closingItEndsItsWarningWhenTheLinkIsUp() {
        val warned = state.value.copy(callFailure = server, problem = Problem(Problem.Kind.OTHER, "Call error"))
        state.value = warned
        failures.close()
        assertNull(state.value.callFailure)
        assertEquals(ErrorSeverity.NONE, state.value.errorSeverity)
        state.value = warned.copy(linkConnected = false)
        failures.close()
        assertNull(state.value.callFailure)
        assertEquals("Call error", state.value.errorMessage)
    }
}
