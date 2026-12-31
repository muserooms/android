package io.github.muserooms.link

import android.os.SystemClock
import android.util.Log
import io.github.muserooms.base.matchesPairing
import io.github.muserooms.base.oneRound
import io.github.muserooms.base.throwIfStopped
import io.github.muserooms.muse.protocol.AvatarSync
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Fetches the owner's avatar over the control link: when it comes up, after a call, and every so often. */
internal class AvatarRounds(
    private val scope: CoroutineScope,
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    /** The Runtime's lock: it also guards what the Runtime sets once, which [store] and [storeDir] read. */
    private val lock: Any,
    private val store: () -> GadgetStateStore?,
    private val storeDir: () -> File?,
    /** The app has started. */
    private val started: () -> Boolean,
    private val link: ControlLink,
    /** Waits from one look to the next. */
    private val pause: suspend (Long) -> Unit = ::delay,
) {
    private var job: Job? = null
    private var loopJob: Job? = null
    /** Whose avatar was fetched last. */
    @Volatile private var owner: String = ""

    /** Stops a fetch that is on; nothing was fetched for anyone. */
    fun forget() {
        job?.cancel()
        job = null
        owner = ""
    }

    /** The owner is [newOwner] now: a fetch for someone else stops. */
    fun keepOnly(newOwner: String) {
        if (newOwner.isEmpty() || (owner.isNotEmpty() && owner != newOwner)) forget()
    }

    /** Looks for a new avatar every so often, and more often in a call. */
    fun ensureLoop() {
        if (loopJob?.isActive == true) return
        loopJob = scope.launch {
            // Interrupt the standby delay on call entry, not on every mic level or phase change.
            _state.map { it.callPhase != CallPhase.IDLE }.distinctUntilChanged().collectLatest { inCall ->
                val interval = if (inCall) IN_CALL_MS else INTERVAL_MS
                while (isActive) {
                    pause(interval)
                    oneRound(TAG, "looking for a new avatar") {
                        val current = _state.value
                        if (current.isPaired && current.linkConnected) fetch()
                    }
                }
            }
        }
    }

    /** Fetches the avatar in the background, unless a fetch is on already. */
    fun fetch(delayMs: Long = 0L): Unit = synchronized(lock) {
        val st = store() ?: return
        val baseDir = storeDir() ?: return
        if (!started()) return
        if (job?.isActive == true) return
        job = scope.launch {
            if (delayMs > 0L) delay(delayMs)
            val pairing = st.loadPairing() ?: return@launch
            val open = link.control ?: return@launch
            val ownerKey = pairing.pairingId
            val session = open.session
            if (open.ownerKey != ownerKey || !session.isReadyAndOpen) return@launch
            owner = ownerKey
            // Only the first fetch shows on screen; later checks keep the avatar already there.
            if (!_state.value.avatarAssets.hasAnyMedia) _state.update { it.copy(avatarLoading = true) }
            val began = SystemClock.elapsedRealtime()
            // The standby portrait and the call avatar both use a white background.
            val synced = try {
                AvatarSync.sync(session, baseDir, ownerKey, preferLight = true) { updated ->
                    if (st.matchesPairing(ownerKey)) {
                        _state.update { s ->
                            if (s.pairedOwnerKey == ownerKey || s.pairedOwnerKey.isEmpty()) s.copy(avatarAssets = updated) else s
                        }
                    }
                }
            } catch (e: Exception) {
                e.throwIfStopped()
                Log.w(TAG, "Avatar sync failed: ${e.javaClass.simpleName}: ${e.message}")
                null
            } finally {
                _state.update { it.copy(avatarLoading = false) }
            }
            Log.i(TAG, "Avatar sync: media=${synced?.hasAnyMedia} in ${SystemClock.elapsedRealtime() - began}ms")
            if (synced == null) return@launch
            if (st.matchesPairing(ownerKey) && _state.value.avatarAssets != synced) {
                _state.update { s ->
                    if (s.pairedOwnerKey == ownerKey || s.pairedOwnerKey.isEmpty()) s.copy(avatarAssets = synced) else s
                }
            }
        }
    }

    private companion object {
        const val TAG = "MuseRooms"
        // Each check is a request to the VM; the avatar also syncs after every call.
        const val INTERVAL_MS = 5 * 60_000L
        const val IN_CALL_MS = 30_000L
    }
}
