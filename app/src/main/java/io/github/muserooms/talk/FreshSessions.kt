package io.github.muserooms.talk

import io.github.muserooms.R
import io.github.muserooms.base.AppTexts
import io.github.muserooms.base.matchesPairing
import io.github.muserooms.base.throwIfStopped
import io.github.muserooms.link.LinkCoordinator
import io.github.muserooms.link.OwnedControlSession
import io.github.muserooms.link.vmIdFor
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.muse.protocol.LinkOutcome
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.muse.protocol.MuseApi
import io.github.muserooms.muse.protocol.MuseVmEntry
import io.github.muserooms.muse.protocol.SavedPairing
import io.github.muserooms.muse.protocol.ServerHosts
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.Problem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Connects a conversation to Muse's VM when no connection is ready for it. */
internal fun interface FreshSessions {
    /**
     * The connection and what stops it, or null when there is none: the call is over, or the screen says why.
     * It runs in [scope]. Without [allowCache] the VM is looked up again.
     */
    suspend fun open(scope: CoroutineScope, allowCache: Boolean): Pair<LinkSession, CompletableDeferred<Unit>>?
}

/** [FreshSessions] for the one conversation of [request]: finds the VM, wakes it and tries twice. */
internal class VmSessions(
    private val request: CallRequest,
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    private val calls: ActiveCall,
    private val links: LinkCoordinator,
    private val controlLink: () -> OwnedControlSession?,
    private val texts: AppTexts,
    private val isNetworkOnline: () -> Boolean,
    /** Refreshes the device's token; false when that failed. */
    private val refreshToken: suspend (SavedPairing) -> Boolean,
    private val retryLink: () -> Unit,
    private val handshakeMs: Long = 20_000L,
    private val pause: suspend (Long) -> Unit = { delay(it) },
    /** The owner's VMs, and the HTTP status when there was an answer. */
    private val fetchVms: suspend (token: String, root: String) -> Pair<List<MuseVmEntry>, Int?> = { token, root -> MuseApi.fetchVmsWithStatus(token, root) },
    private val wakeVm: suspend (vmId: String) -> Unit = { request.store.wake(request.pairing, it) },
) : FreshSessions {
    private val st: GadgetStateStore = request.store
    private val pairing = request.pairing
    private val ownerKey = pairing.pairingId
    private val apiRoot = ServerHosts.apiRoot(pairing.apiUrlV2)

    private fun on() = calls.isOn(request.gen)

    private fun connectedVmId() = controlLink().vmIdFor(ownerKey)

    override suspend fun open(scope: CoroutineScope, allowCache: Boolean): Pair<LinkSession, CompletableDeferred<Unit>>? {
        if (!on()) return null
        val connectedVm = connectedVmId()
        val cached = if (allowCache) links.cachedTarget(ownerKey, connectedVm) else null
        val target = cached ?: findTarget(connectedVm) ?: return null
        return connect(scope, target)
    }

    private suspend fun findTarget(connectedVm: String?): LinkCoordinator.CachedVmTarget? {
        var (vms, status) = fetchVms(pairing.accessToken, apiRoot)
        if (!on()) return null
        if (status == 401) {
            val updated = refreshToken(pairing)
            if (!on() || !st.matchesPairing(ownerKey)) return null
            if (!updated) {
                warn { Problem(Problem.Kind.OTHER, texts.get(R.string.error_token_refresh_failed, "Could not refresh token. Please try again shortly.")) }
                return null
            }
            val refreshed = st.loadPairing()?.takeIf { it.pairingId == ownerKey } ?: return null
            val retry = fetchVms(refreshed.accessToken, apiRoot)
            vms = retry.first
            status = retry.second
        }
        if (!on()) return null
        if (vms.isEmpty()) {
            warn {
                if (isNetworkOnline()) {
                    Problem(Problem.Kind.OTHER, texts.format(
                        R.string.error_fetch_vms_failed,
                        "Could not fetch Muse VMs (HTTP %1\$s)",
                        status ?: texts.get(R.string.error_connection_failed_short, "connection failed"),
                    ))
                } else {
                    Problem(Problem.Kind.NO_WIFI, texts.get(R.string.error_wifi_disconnected, "Wi-Fi is disconnected"))
                }
            }
            return null
        }
        val targetVm: MuseVmEntry = if (connectedVm != null) MuseApi.requireVm(vms, connectedVm)
            else requireNotNull(MuseApi.selectVm(vms, pairing.preferredVmId))
        val targetVmId = MuseApi.vmSessionId(targetVm)
        if (targetVmId.isEmpty()) {
            warn { Problem(Problem.Kind.OTHER, texts.get(R.string.error_vm_id_unresolved, "Could not resolve target Muse VM ID")) }
            return null
        }
        return links.cacheVmTarget(ownerKey, targetVmId, targetVm.vmAuthToken, ServerHosts.noiseHost(pairing.noiseHost))
    }

    private suspend fun connect(scope: CoroutineScope, found: LinkCoordinator.CachedVmTarget): Pair<LinkSession, CompletableDeferred<Unit>>? {
        var target = found
        val targetVmId = target.vmId
        for (attempt in 1..2) {
            if (!on()) return null
            val stopDef = CompletableDeferred<Unit>()
            val candidate = links.callSession(target, pairing.nodeId, st)
            val sessJob = scope.launch {
                val outcome = candidate.run(stopDef)
                if (outcome == LinkOutcome.UNREACHABLE && attempt == 1 && on()) {
                    showWaking()
                    wakeVm(targetVmId)
                }
            }
            try {
                candidate.waitTransportReady(handshakeMs)
                if (!on()) {
                    stopDef.complete(Unit)
                    sessJob.cancel()
                    return null
                }
                // The conversation woke the VM: the link for commands need not wait out its rest.
                if (connectedVmId() == null) retryLink()
                return candidate to stopDef
            } catch (e: Exception) {
                stopDef.complete(Unit)
                // One that hangs in its handshake does not look at the stop.
                if (e is CancellationException) sessJob.cancel()
                e.throwIfStopped()
                sessJob.join()
                if (!on()) return null
                if (attempt == 1) target = targetAfterWaking(target) ?: return null
            }
        }
        warn { Problem(Problem.Kind.OTHER, texts.get(R.string.error_vm_connect_timeout, "Timed out connecting to Muse VM. Please try again shortly.")) }
        return null
    }

    private suspend fun targetAfterWaking(target: LinkCoordinator.CachedVmTarget): LinkCoordinator.CachedVmTarget? {
        showWaking()
        pause(4_000L)
        if (!on()) return null
        val latestAccess = st.loadPairing()?.takeIf { it.pairingId == ownerKey }?.accessToken ?: return null
        val refreshedVms = fetchVms(latestAccess, apiRoot).first
        val updated = MuseApi.requireVm(refreshedVms, target.vmId)
        return links.cacheVmTarget(ownerKey, target.vmId, updated.vmAuthToken, target.noiseHost)
    }

    private fun showWaking() = _state.update { s ->
        if (on() && s.callPhase != CallPhase.IDLE) {
            s.copy(callPhase = CallPhase.WAKING_VM)
        } else s
    }

    private fun warn(problem: () -> Problem) = _state.update { s ->
        if (on()) s.copy(problem = problem()) else s
    }
}
