package io.github.muserooms.link

import android.util.Log
import io.github.muserooms.R
import io.github.muserooms.base.AppTexts
import io.github.muserooms.command.matchesPairing
import io.github.muserooms.muse.protocol.AvatarAssets
import io.github.muserooms.muse.protocol.AvatarSync
import io.github.muserooms.muse.protocol.GadgetService
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.muse.protocol.LinkOutcome
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.muse.protocol.SavedPairing
import io.github.muserooms.muse.protocol.ServiceEvent
import io.github.muserooms.muse.protocol.WaitReason
import io.github.muserooms.service.CallDiagnostics
import io.github.muserooms.service.ErrorSeverity
import io.github.muserooms.service.MuseRoomsUiState
import io.github.muserooms.talk.ChatTargets
import io.github.muserooms.talk.EndCallSender
import java.io.File
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The control link to Muse, as those who write to her over it see it. */
internal interface ControlLink {
    /** The link that was registered last; its session may have closed since. */
    val control: OwnedControlSession?
    /** The owner and the VM the link chose last. */
    val lastVm: Pair<String, String>?
    /** Cuts short a wait of the service, if it is in one. */
    fun retryNow()
}

/**
 * The connection to Muse: runs the SDK's service, keeps the control link it registers, and turns the service's events
 * into screen state. What the rest of the app does about it is in [Room].
 */
internal class MuseLink(
    private val scope: CoroutineScope,
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    /** The Runtime's lock: it also guards what the Runtime sets once, which [store] and [Room] read. */
    private val lock: Any,
    private val store: () -> GadgetStateStore?,
    private val storeDir: () -> File?,
    private val links: LinkCoordinator,
    private val endCalls: EndCallSender,
    private val texts: AppTexts,
    private val room: Room,
) : ControlLink, NetworkReturn.Link {
    /** The rest of the app, as the link needs it. */
    interface Room {
        val inCall: Boolean
        /** The app has started, so a service can be made. */
        val started: Boolean
        fun newService(store: GadgetStateStore, onEvent: (ServiceEvent) -> Unit): GadgetService
        fun closeSoundPlayer()
        fun clearWifiWarning()
        fun serviceWaits(reason: WaitReason)
        fun mainChatNames(): Set<String>
        fun savedPinned(ownerKey: String): String
        /** The link is up, and the screen shows it. */
        fun connected(session: LinkSession, ownerKey: String)
        /** The pairing is gone, or Muse says so. */
        fun unpaired(hangupReason: String, message: String)
    }

    /**
     * The SDK's connection service (refresh, VM lookup, control link, reconnects), with this app's
     * policy: let a sleeping VM rest, honour vm_state SUSPENDED, and wait while offline.
     */
    @Volatile private var service: GadgetService? = null
    private var serviceJob: Job? = null
    private val active = AtomicReference<OwnedControlSession?>(null)
    private val nextSessionSeq = AtomicLong(0L)
    @Volatile private var lastWaitReason: WaitReason? = null
    @Volatile override var lastVm: Pair<String, String>? = null
        private set

    override val control: OwnedControlSession? get() = active.get()
    override val waiting: Boolean get() = service?.isWaiting == true

    override fun retryNow() { service?.retryNow() }

    /** Forgets the control link; the service makes a new one when it can. */
    fun forget() = active.set(null)

    /** The control link is open, and is [ownerKey]'s when one is given. */
    fun isLive(ownerKey: String? = null): Boolean {
        val cur = active.get() ?: return false
        if (!cur.session.isReadyAndOpen) {
            active.compareAndSet(cur, null)
            return false
        }
        return ownerKey == null || cur.ownerKey == ownerKey
    }

    /** Forgets the control link unless it is open and belongs to the owner paired now. */
    fun dropStale() {
        active.updateAndGet { cur ->
            val liveOwner = store()?.loadPairing()?.pairingId ?: ""
            if (liveOwner.isNotEmpty() && cur?.ownerKey == liveOwner && cur.session.isReadyAndOpen) cur else null
        }
    }

    /** A new pairing: the service sees it within a second; cut any wait so it connects now. */
    fun connectNewOwner(ownerKey: String) {
        links.clearPrewarmedVoiceLink(clearVmCache = links.cachedVmTarget?.ownerKey != ownerKey)
        ensureService()
        service?.retryNow()
    }

    /** The owner asks for a new connection. */
    fun reconnectNow() {
        // A call end still waiting for its acknowledgement keeps its warning: it says why the
        // wake word is paused, and reconnecting does not settle it.
        _state.update { endCalls.withoutError(it) }
        reconnect()
    }

    /** Drops the control link (if any) and connects again without waiting. */
    fun reconnect() {
        links.clearPrewarmedVoiceLink(clearVmCache = false)
        active.set(null)
        _state.update { s ->
            if (s.isPaired && s.linkConnected) s.copy(
                linkConnected = false,
                linkStatusText = texts.format(R.string.status_reconnecting, "%1\$s reconnecting…", s.museName),
            ) else s
        }
        ensureService()
        service?.reconnect()
    }

    /** Starts the service, unless it runs already or the app has not started. */
    fun ensureService() {
        if (!room.started) return
        val st = store() ?: return
        synchronized(lock) {
            if (serviceJob?.isActive == true) return
            val made = room.newService(st, ::onServiceEvent)
            service = made
            serviceJob = scope.launch { made.run() }
        }
    }

    fun stopService() = synchronized(lock) {
        service?.stop()
        serviceJob?.cancel()
        service = null
        serviceJob = null
    }

    /** Turns the service's events into screen state. Runs on the service's thread. */
    internal fun onServiceEvent(event: ServiceEvent) {
        val st = store() ?: return
        val owner = st.loadPairing()?.pairingId.orEmpty()
        when (event) {
            is ServiceEvent.Waiting -> {
                // Says why the mark is not blue yet: offline, a token retry, a resting VM, a backoff.
                if (event.reason != lastWaitReason || event.reason == WaitReason.RETRY) {
                    Log.i(TAG, "Muse link waits ${event.delayMs / 1000}s: ${event.reason}")
                }
                lastWaitReason = event.reason
                val resting = event.reason == WaitReason.VM_RESTING
                if (resting != _state.value.linkResting) _state.update { it.copy(linkResting = resting) }
                onServiceWaiting(event.reason)
            }
            is ServiceEvent.VmChosen -> {
                room.clearWifiWarning()
                lastVm = owner to event.vmId
                _state.update { s ->
                    val seen = s.observeVm(owner, event.vmId, event.suspended)
                    if (event.suspended && st.matchesPairing(owner)) seen.copy(linkConnected = false) else seen
                }
            }
            is ServiceEvent.Registered -> {
                val connection = event.connection ?: return
                CallDiagnostics.record("control", "registered")
                if (_state.value.linkResting) _state.update { it.copy(linkResting = false) }
                onRegistered(
                    ownerKey = connection.pairing.pairingId,
                    pairingUsername = connection.pairing.username,
                    vmId = connection.vmId,
                    vmAuthToken = connection.vm.vmAuthToken,
                    noiseHost = connection.noiseHost,
                    session = connection.session,
                    resolvedMuseName = event.museName,
                )
            }
            is ServiceEvent.Disconnected -> onControlLinkClosed(owner, event.outcome)
            is ServiceEvent.TokenRefused ->
                room.unpaired("refresh_rejected", texts.get(R.string.error_device_token_rejected, "Device token rejected. Please pair again."))
            ServiceEvent.Unpaired -> if (_state.value.isPaired && st.loadPairing() == null) {
                room.unpaired("remote_unpair", texts.get(R.string.error_remote_unpaired, "Unpaired from Muse"))
            }
            is ServiceEvent.CommandsOmitted -> Log.w(TAG, "Commands left out of the registration: ${event.names}")
            ServiceEvent.SdkTokenChanged -> Log.w(TAG, "The SDK token changed since pairing; pair again if Muse refuses")
            is ServiceEvent.Connecting -> Unit
        }
    }

    private fun onServiceWaiting(reason: WaitReason) {
        room.serviceWaits(reason)
        when (reason) {
            WaitReason.OFFLINE -> _state.update {
                if (!it.isPaired) it else it.copy(
                    linkConnected = false,
                    linkStatusText = texts.get(R.string.status_wifi_disconnected, "Wi-Fi disconnected"),
                    errorSeverity = ErrorSeverity.NETWORK_WARNING,
                    errorMessage = texts.get(R.string.error_wifi_disconnected, "Wi-Fi is disconnected"),
                )
            }
            WaitReason.TOKEN -> _state.update {
                if (!it.isPaired) it else it.copy(
                    linkConnected = false,
                    linkStatusText = texts.get(R.string.status_waiting_auth_refresh, "Waiting to refresh auth"),
                    errorSeverity = ErrorSeverity.NETWORK_WARNING,
                    errorMessage = texts.get(R.string.error_token_refresh_temp, "Temporary token refresh failure. Retrying."),
                )
            }
            WaitReason.NO_VM -> _state.update {
                if (!it.isPaired) it else it.copy(linkConnected = false, linkStatusText = texts.get(R.string.status_waiting_vm, "Waiting for VM"))
            }
            WaitReason.UNPAIRED -> _state.update {
                if (it.isPaired) it else it.copy(linkConnected = false, linkStatusText = texts.get(R.string.status_unpaired, "Unpaired"))
            }
            WaitReason.RETRY, WaitReason.VM_RESTING -> Unit
        }
    }

    /** The control link ended: drop what belonged to it and say the device is reconnecting. */
    private fun onControlLinkClosed(ownerKey: String, outcome: LinkOutcome) {
        room.closeSoundPlayer()
        active.updateAndGet { cur -> if (cur != null && !cur.session.isReadyAndOpen) null else cur }
        if (outcome == LinkOutcome.UNPAIRED) {
            // The service already marked and removed the pairing.
            room.unpaired("remote_unpair", texts.get(R.string.error_remote_unpaired, "Unpaired from Muse"))
            return
        }
        if (outcome == LinkOutcome.STOPPED || store()?.matchesPairing(ownerKey) != true) return
        _state.update { s ->
            if (isLive(ownerKey)) s
            else s.copy(
                linkConnected = false,
                linkStatusText = if (s.isPaired) {
                    texts.format(R.string.status_reconnecting, "%1\$s reconnecting…", s.museName)
                } else {
                    texts.get(R.string.status_unpaired, "Unpaired")
                },
            )
        }
    }

    internal fun onRegistered(
        ownerKey: String,
        pairingUsername: String,
        vmId: String,
        vmAuthToken: String,
        noiseHost: String,
        session: LinkSession,
        resolvedMuseName: String?,
        sessionSeq: Long = nextSessionSeq.incrementAndGet(),
    ) {
        val st = store()
        if (ownerKey.isEmpty() || !session.isReadyAndOpen) return
        if (st != null && !st.matchesPairing(ownerKey)) return
        val link = active.updateAndGet { cur ->
            when {
                cur == null -> OwnedControlSession(ownerKey, session, sessionSeq)
                cur.ownerKey == ownerKey && cur.session === session -> cur
                cur.ownerKey == ownerKey && cur.session.isReadyAndOpen && cur.seq > sessionSeq -> cur
                else -> OwnedControlSession(ownerKey, session, sessionSeq)
            }
        }
        if (link == null || link.session !== session || !session.isReadyAndOpen) {
            if (link?.session === session && !session.isReadyAndOpen) {
                active.compareAndSet(link, null)
            }
            return
        }
        if (st != null && !st.matchesPairing(ownerKey)) {
            active.compareAndSet(link, null)
            return
        }
        links.cacheVmTarget(ownerKey, vmId, vmAuthToken, noiseHost)
        val baseDir = storeDir()
        val diskAvatar = if (st != null && baseDir != null) {
            val (liveOwner, loaded) = AvatarSync.reconcileAndLoadCache(baseDir) {
                st.loadPairing()?.pairingId ?: ""
            }
            if (liveOwner == ownerKey) loaded else return
        } else {
            AvatarAssets()
        }
        val name = resolvedMuseName?.takeIf { it.isNotBlank() } ?: "Muse"
        val keptChats = ChatTargets.takeOver(baseDir, ownerKey, vmId, room.mainChatNames())
        _state.update { prev ->
            if (active.get() !== link || !session.isReadyAndOpen || (st != null && !st.matchesPairing(ownerKey))) {
                prev
            } else {
                val sameOwner = prev.pairedOwnerKey == ownerKey
                endCalls.withoutError(prev.copy(
                    isPaired = true,
                    pairedOwnerKey = ownerKey,
                    chats = keptChats ?: if (sameOwner) prev.chats else ChatTargets.load(baseDir, ownerKey, room.mainChatNames()),
                    pairedUsername = pairingUsername,
                    museName = name,
                    linkConnected = true,
                    linkStatusText = texts.format(R.string.status_connected, "%1\$s connected", name),
                    suspendedVmId = null,
                    avatarAssets = if (!sameOwner) {
                        diskAvatar
                    } else if (prev.avatarAssets.ownerKey == ownerKey && prev.avatarAssets.hasAnyMedia) {
                        prev.avatarAssets
                    } else {
                        diskAvatar
                    },
                    pinnedNotice = if (sameOwner) prev.pinnedNotice else room.savedPinned(ownerKey),
                    transcriptText = if (sameOwner) prev.transcriptText else "",
                ))
            }
        }
        if (endCalls.hasPending(ownerKey)) {
            scope.launch {
                endCalls.flush(ownerKey)
            }
        }
        if (!room.inCall) links.ensurePrewarmedVoiceLink()
        room.connected(session, ownerKey)
    }

    /** Refreshes the device's tokens: whether it worked, and the server's answer. */
    suspend fun rotateToken(pairing: SavedPairing): Pair<Boolean, Int?> {
        val st = store() ?: return false to null
        val result = st.refresh(pairing)
        if (result.first || result.second == 401) links.clearPrewarmedVoiceLink(clearVmCache = true)
        if (result.second == 401 && st.loadPairing() == null) {
            room.unpaired("refresh_rejected", texts.get(R.string.error_device_token_rejected, "Device token rejected. Please pair again."))
        }
        return result
    }

    private companion object {
        const val TAG = "MuseRooms"
    }
}
