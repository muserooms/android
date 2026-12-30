package io.github.muserooms.link

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.util.Log
import io.github.muserooms.R
import io.github.muserooms.base.AppTexts
import io.github.muserooms.muse.protocol.WaitReason
import io.github.muserooms.service.CallPhase
import io.github.muserooms.service.ErrorSeverity
import io.github.muserooms.service.MuseRoomsUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Follows the network, and has the link to Muse connect at once when it comes back. */
internal class NetworkReturn(
    private val scope: CoroutineScope,
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    private val texts: AppTexts,
    private val context: () -> Context?,
    private val link: Link,
    private val elapsedMs: () -> Long = SystemClock::elapsedRealtime,
) {
    /** The part of the link this needs. */
    interface Link {
        /** The service is in a wait that [retryNow] cuts short. */
        val waiting: Boolean
        fun retryNow()
    }

    private var lastKick = 0L
    private var validated = false
    /** When the network last came up; a kick kept for the service's next wait expires after a while. */
    @Volatile private var upAt = 0L
    /** Wi-Fi came up but the kick had to wait (a call, the debounce); try again when that clears. */
    @Volatile var kickPending = false
        private set
    private val kickLock = Any()

    /**
     * When Wi-Fi comes (back), connect at once instead of waiting out the link loop's
     * backoff, which can be a minute or more; nobody should have to press reconnect.
     */
    fun watch(ctx: Context) {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        _state.update { it.copy(networkUp = isOnline()) }
        runCatching {
            cm.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onLost(network: android.net.Network) = lost()
                override fun onCapabilitiesChanged(network: android.net.Network, caps: NetworkCapabilities) =
                    changed(caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED))
            })
        }.onFailure { Log.w(TAG, "No network callback", it) }
    }

    internal fun lost() {
        validated = false
        kickPending = false
        _state.update { it.copy(networkUp = false) }
    }

    /** What the network can do changed; [nowValidated] when it reaches the internet. */
    internal fun changed(nowValidated: Boolean) {
        // Capabilities change often (signal strength); only the step into "validated" counts.
        val cameUp = nowValidated && !validated
        validated = nowValidated
        if (nowValidated != _state.value.networkUp) _state.update { it.copy(networkUp = nowValidated) }
        if (!nowValidated) kickPending = false
        if (!cameUp) return
        upAt = elapsedMs()
        kickPending = true
        tryKick()
    }

    /** The service begins a wait: a kept kick runs now. */
    fun serviceWaits(reason: WaitReason) {
        if (kickPending && (reason == WaitReason.RETRY || reason == WaitReason.OFFLINE)) {
            // The service sets its waiting flag as it enters the wait, just after this event.
            scope.launch { delay(200); tryKick() }
        }
    }

    /** Runs a pending Wi-Fi kick if nothing stands in the way; a call or the debounce keeps it pending. */
    fun tryKick(): Unit = synchronized(kickLock) {
        if (!kickPending) return
        val st = _state.value
        if (st.callPhase != CallPhase.IDLE) return
        if (!st.isPaired || st.linkConnected || st.errorSeverity == ErrorSeverity.AUTH_REQUIRED || st.suspendedVmId != null) {
            kickPending = false
            return
        }
        val now = elapsedMs()
        if (now - upAt > KICK_KEEP_MS) {
            kickPending = false
            return
        }
        // Only a wait is cut short. Mid-handshake, or before the service starts (as right after the
        // Echo Show starts), the kick is kept: an attempt made before Wi-Fi was up fails and then
        // waits out its backoff, and serviceWaits runs the kick when that wait begins.
        if (!link.waiting) return
        if (now - lastKick < 10_000L) return
        lastKick = now
        kickPending = false
        Log.i(TAG, "Network is up; reconnecting now")
        clearWarning()
        link.retryNow()
    }

    /** Clears only the Wi-Fi warning: a pending call end must keep saying why the wake word is paused. */
    fun clearWarning() {
        val wifi = texts.get(R.string.error_wifi_disconnected, "Wi-Fi is disconnected")
        _state.update { if (it.errorMessage == wifi) it.copy(errorSeverity = ErrorSeverity.NONE, errorMessage = "") else it }
    }

    fun isOnline(): Boolean {
        val ctx = context() ?: return false
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private companion object {
        const val TAG = "MuseRooms"
        /** How long a Wi-Fi kick waits for the service to enter a wait it can cut short. */
        const val KICK_KEEP_MS = 120_000L
    }
}
