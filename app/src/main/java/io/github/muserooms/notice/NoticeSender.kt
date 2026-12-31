package io.github.muserooms.notice

import android.os.SystemClock
import android.util.Log
import io.github.muserooms.base.oneRound
import io.github.muserooms.base.throwIfStopped
import io.github.muserooms.link.ControlLink
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.muse.protocol.SavedPairing
import io.github.muserooms.muse.protocol.sendChat
import io.github.muserooms.state.MuseRoomsUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Asks Muse for the owner's scheduled notices ([NoticeControls]) when they are due. */
internal class NoticeSender(
    private val scope: CoroutineScope,
    private val state: StateFlow<MuseRoomsUiState>,
    private val store: () -> GadgetStateStore?,
    private val link: ControlLink,
    private val elapsedMs: () -> Long = SystemClock::elapsedRealtime,
    private val pause: suspend (Long) -> Unit = { delay(it) },
    private val wake: suspend (GadgetStateStore, SavedPairing, String) -> Unit = { st, pairing, vm -> st.wake(pairing, vm) },
) {
    private var loopJob: Job? = null

    /** Sends [n] at once, due or not. */
    fun sendNow(n: NoticeControls.Notice) { scope.launch { send(n) } }

    /** Checks twice a minute for scheduled notices that are due and sends them to Muse. */
    fun ensureLoop() {
        if (loopJob?.isActive == true) return
        loopJob = scope.launch {
            while (isActive) {
                oneRound(TAG, "looking for due notices") {
                    if (state.value.isPaired) {
                        for (n in NoticeControls.takeDue(java.time.LocalDateTime.now())) launch { oneRound(TAG, "notice ${n.name}") { send(n) } }
                    }
                }
                delay(30_000L)
            }
        }
    }

    /**
     * Sends a due notice to Muse in the device's own chat. A sleeping VM is woken for it (the one
     * exception to never waking it), and the control link is given a few minutes to come up.
     */
    internal suspend fun send(n: NoticeControls.Notice) {
        val st = store() ?: return NoticeControls.settled(n)
        val pairing = st.loadPairing() ?: return NoticeControls.settled(n)
        fun readyLink() = link.control?.takeIf { it.ownerKey == pairing.pairingId && it.session.isReadyAndOpen }
        if (readyLink() == null) {
            // It can rest without the server's list saying so: then it only does not answer.
            val sleeping = state.value.suspendedVmId ?: link.lastVm?.takeIf { it.first == pairing.pairingId && state.value.linkResting }?.second
            if (sleeping != null) {
                Log.i(TAG, "Waking the VM for notice ${n.name}")
                try {
                    wake(st, pairing, sleeping)
                } catch (e: Exception) {
                    e.throwIfStopped()
                    // The link may still come up by itself, so the notice waits for it all the same.
                    Log.w(TAG, "Waking for notice ${n.name} failed: ${e.javaClass.simpleName}: ${e.message}")
                }
                link.retryNow()
            }
        }
        val until = elapsedMs() + 4 * 60_000L
        var open = readyLink()
        var looks = 0
        while (open == null && elapsedMs() < until) {
            pause(3_000L)
            // Waking takes a while, and a link that found the VM asleep waits minutes before it looks again.
            if (++looks % 5 == 0 && state.value.linkResting) link.retryNow()
            open = readyLink()
        }
        if (open == null) {
            Log.w(TAG, "Notice ${n.name} not sent: no link to Muse")
            NoticeControls.notSent(n)
            return
        }
        val chat = NoticeControls.chat()
        try {
            open.session.sendChat(NoticeControls.message(n), sessionId = chat)
            NoticeControls.settled(n)
            Log.i(TAG, "Notice ${n.name} sent")
        } catch (e: Exception) {
            e.throwIfStopped()
            // A chat id the server no longer knows (or never made) is dropped; the next send makes a new one.
            val again = NoticeControls.neverArrived(e) && NoticeControls.sendAgain(n)
            if (!again) NoticeControls.settled(n)
            Log.w(TAG, "Notice ${n.name} not sent${if (again) ", trying again" else ""}: ${e.javaClass.simpleName}: ${e.message}")
            if (NoticeControls.chatInDoubt(e)) NoticeControls.resetChat()
        }
    }

    private companion object {
        const val TAG = "MuseRooms"
    }
}
