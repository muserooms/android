package io.github.muserooms.notice.scheduled

import android.os.SystemClock
import android.util.Log
import io.github.muserooms.base.RightClock
import io.github.muserooms.base.oneRound
import io.github.muserooms.base.throwIfStopped
import io.github.muserooms.link.ControlLink
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.muse.protocol.sendChat
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.talk.chat.ChatFailure
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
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
    private val clock: RightClock,
    private val elapsedMs: () -> Long = SystemClock::elapsedRealtime,
    private val pause: suspend (Long) -> Unit = { delay(it) },
) {
    private var loopJob: Job? = null

    /** Sends [n] at once, due or not. */
    fun sendNow(n: ScheduledNotice) { scope.launch { send(n) } }

    /** Checks twice a minute for scheduled notices that are due and sends them to Muse. */
    fun ensureLoop() {
        if (loopJob?.isActive == true) return
        loopJob = scope.launch {
            while (isActive) {
                oneRound(TAG, "looking for due notices") {
                    // At a wrong time it would take the wrong ones, and note them as sent.
                    val now = clock.now()?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), ZoneId.systemDefault()) }
                    if (now != null && state.value.isPaired) {
                        for (n in NoticeControls.takeDue(now)) launch { oneRound(TAG, "notice ${n.name}") { send(n) } }
                    }
                }
                delay(30_000L)
            }
        }
    }

    /**
     * Sends a due notice to Muse in the device's own chat. While the control link is down it is given a few
     * minutes to come up; the connection service wakes a VM that does not answer.
     */
    internal suspend fun send(n: ScheduledNotice) {
        val st = store() ?: return NoticeControls.settled(n)
        val pairing = st.loadPairing() ?: return NoticeControls.settled(n)
        fun readyLink() = link.control?.takeIf { it.ownerKey == pairing.pairingId && it.session.isReadyAndOpen }
        if (readyLink() == null && state.value.vmUnreachable) link.retryNow()
        val until = elapsedMs() + 4 * 60_000L
        var open = readyLink()
        var looks = 0
        while (open == null && elapsedMs() < until) {
            pause(3_000L)
            // Waking takes a while, and the service waits up to a minute between two tries.
            if (++looks % 5 == 0 && state.value.vmUnreachable) link.retryNow()
            open = readyLink()
        }
        if (open == null) {
            Log.w(TAG, "Notice ${n.name} not sent: no link to Muse")
            NoticeControls.notSent(n)
            return
        }
        val chat = NoticeControls.chat()
        try {
            open.session.sendChat(n.message(), sessionId = chat)
            NoticeControls.settled(n)
            Log.i(TAG, "Notice ${n.name} sent")
        } catch (e: Exception) {
            e.throwIfStopped()
            // A chat id the server no longer knows (or never made) is dropped; the next send makes a new one.
            val again = ChatFailure.neverArrived(e) && NoticeControls.sendAgain(n)
            if (!again) NoticeControls.settled(n)
            Log.w(TAG, "Notice ${n.name} not sent${if (again) ", trying again" else ""}: ${e.javaClass.simpleName}: ${e.message}")
            if (ChatFailure.chatInDoubt(e)) NoticeControls.resetChat()
        }
    }

    private companion object {
        const val TAG = "MuseRooms"
    }
}
