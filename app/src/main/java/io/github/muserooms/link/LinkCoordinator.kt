package io.github.muserooms.link

import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import io.github.muserooms.muse.protocol.DeviceDescription
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.muse.protocol.LinkOutcome
import io.github.muserooms.muse.protocol.LinkSession

private const val TARGET_MAX_AGE_MS = 25 * 60_000L

/** The open control link and the pairing it belongs to. */
internal data class OwnedControlSession(
    val ownerKey: String,
    val session: LinkSession,
    val seq: Long,
)

/** The VM this link leads to, when it belongs to [owner]. */
internal fun OwnedControlSession?.vmIdFor(owner: String): String? = this?.takeIf { it.ownerKey == owner }?.session?.vmId

private fun conversationSession(target: LinkCoordinator.CachedVmTarget, device: DeviceDescription, owned: () -> Boolean) = LinkSession(
    noiseHost = target.noiseHost,
    vmId = target.vmId,
    vmAuthToken = target.vmAuthToken,
    device = device,
    registerDevice = false,
    appId = "hatch-web",
    ownerGuard = owned,
)

internal class LinkCoordinator(
    private val scope: CoroutineScope,
    private val store: () -> GadgetStateStore?,
    private val connected: () -> Boolean,
    private val isCallActive: () -> Boolean,
    private val isNetworkOnline: () -> Boolean,
    private val buildDeviceDescription: (String) -> DeviceDescription,
    private val elapsedMs: () -> Long = SystemClock::elapsedRealtime,
    private val pause: suspend (Long) -> Unit = { delay(it) },
    /** The session of one conversation; it goes on only for as long as the last argument says so. */
    private val newSession: (CachedVmTarget, DeviceDescription, () -> Boolean) -> LinkSession = ::conversationSession,
) {
    class CachedVmTarget(
        val ownerKey: String,
        val vmId: String,
        val vmAuthToken: String,
        val noiseHost: String,
        val cachedAtElapsedMs: Long,
    ) {
        fun usableBy(owner: String, connectedVm: String?, now: Long): Boolean =
            ownerKey == owner && (connectedVm == null || vmId == connectedVm) &&
                now - cachedAtElapsedMs < TARGET_MAX_AGE_MS
    }

    class PrewarmedVoiceLink(
        val target: CachedVmTarget,
        val session: LinkSession,
        val stopSignal: CompletableDeferred<Unit>,
        val job: Job,
        val createdAtElapsedMs: Long,
    )

    val owner get() = synchronized(prewarmLock) { prewarmedVoiceLink?.target?.ownerKey }
    private val prewarmLock = Any()
    @Volatile
    var cachedVmTarget: CachedVmTarget? = null
    private var prewarmedVoiceLink: PrewarmedVoiceLink? = null
    private var prewarmLauncherJob: Job? = null

    fun cachedTarget(owner: String, connectedVm: String? = null): CachedVmTarget? =
        cachedVmTarget?.takeIf { it.usableBy(owner, connectedVm, elapsedMs()) }

    fun cacheVmTarget(
        ownerKey: String,
        vmId: String,
        vmAuthToken: String,
        noiseHost: String,
    ): CachedVmTarget = CachedVmTarget(
        ownerKey, vmId, vmAuthToken, noiseHost, elapsedMs(),
    ).also { cachedVmTarget = it }

    fun callSession(target: CachedVmTarget, nodeId: String, st: GadgetStateStore) =
        newSession(target, buildDeviceDescription(nodeId)) { st.loadPairing()?.pairingId == target.ownerKey }

    fun clearPrewarmedVoiceLink(clearVmCache: Boolean) {
        synchronized(prewarmLock) {
            prewarmLauncherJob?.cancel()
            prewarmLauncherJob = null
            prewarmedVoiceLink?.end()
            prewarmedVoiceLink = null
            if (clearVmCache) {
                cachedVmTarget = null
            }
        }
    }

    fun takePrewarmedVoiceLink(ownerKey: String, connectedVm: String?): PrewarmedVoiceLink? {
        synchronized(prewarmLock) {
            prewarmLauncherJob?.cancel()
            prewarmLauncherJob = null
            val existing = prewarmedVoiceLink ?: return null
            prewarmedVoiceLink = null
            val now = elapsedMs()
            if (existing.target.usableBy(ownerKey, connectedVm, now) &&
                now - existing.createdAtElapsedMs < TARGET_MAX_AGE_MS &&
                existing.session.isReadyAndOpen
            ) {
                return existing
            }
            existing.end()
            return null
        }
    }

    /** [duringCall]: also while a conversation is on, for the one that takes its place. */
    fun ensurePrewarmedVoiceLink(delayMs: Long = 0L, duringCall: Boolean = false) {
        val st = store() ?: return
        val pairing = st.loadPairing() ?: return
        val target = cachedTarget(pairing.pairingId) ?: return
        if (!mayPrewarm(duringCall)) return

        synchronized(prewarmLock) {
            if (prewarmedVoiceLink?.stillServes(target) == true) return
            prewarmLauncherJob?.cancel()
            prewarmLauncherJob = scope.launch {
                if (delayMs > 0L) pause(delayMs)
                if (mayPrewarm(duringCall)) prewarm(st)
            }
        }
    }

    private fun mayPrewarm(duringCall: Boolean) = (duringCall || !isCallActive()) && isNetworkOnline()

    private fun PrewarmedVoiceLink.stillServes(wanted: CachedVmTarget): Boolean {
        val now = elapsedMs()
        return target.usableBy(wanted.ownerKey, wanted.vmId, now) && job.isActive && now - createdAtElapsedMs < TARGET_MAX_AGE_MS
    }

    /** Opens a link to the VM of whoever is paired by now, and waits until it is ready. */
    private suspend fun prewarm(st: GadgetStateStore) {
        val pairing = st.loadPairing() ?: return
        val target = cachedTarget(pairing.pairingId) ?: return
        val link = newLink(target, callSession(target, pairing.nodeId, st))
        putInPlace(link)
        link.job.start()
        try {
            link.session.waitTransportReady(20_000L)
            Log.i("MuseRooms", "Voice Noise session prewarmed in ${elapsedMs() - link.createdAtElapsedMs}ms (vm=${target.vmId})")
        } catch (e: Exception) {
            synchronized(prewarmLock) {
                // A call may have taken ownership while this launcher was being cancelled.
                if (prewarmedVoiceLink === link) {
                    prewarmedVoiceLink = null
                    link.end()
                }
            }
            if (e is CancellationException) throw e
        }
    }

    /** The job runs [session] once it is started. */
    private fun newLink(target: CachedVmTarget, session: LinkSession): PrewarmedVoiceLink {
        val stop = CompletableDeferred<Unit>()
        lateinit var link: PrewarmedVoiceLink
        val job = scope.launch(start = CoroutineStart.LAZY) { ended(link, session.run(stop)) }
        link = PrewarmedVoiceLink(target, session, stop, job, createdAtElapsedMs = elapsedMs())
        return link
    }

    private fun putInPlace(link: PrewarmedVoiceLink) = synchronized(prewarmLock) {
        prewarmedVoiceLink?.end()
        prewarmedVoiceLink = link
    }

    /** The server closes links that idle: another one is made, unless this one was turned away at once. */
    private fun ended(link: PrewarmedVoiceLink, outcome: LinkOutcome) {
        val again = synchronized(prewarmLock) {
            if (prewarmedVoiceLink !== link) return
            prewarmedVoiceLink = null
            outcome == LinkOutcome.CLOSED && connected() && !isCallActive() && elapsedMs() - link.createdAtElapsedMs >= 15_000L
        }
        if (again) ensurePrewarmedVoiceLink(delayMs = 5_000L)
    }

    private fun PrewarmedVoiceLink.end() {
        stopSignal.complete(Unit)
        job.cancel()
    }
}
