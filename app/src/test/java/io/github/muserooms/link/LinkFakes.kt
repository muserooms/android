package io.github.muserooms.link

import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.muse.protocol.SavedPairing
import io.github.muserooms.service.MuseRoomsRuntime
import kotlinx.coroutines.CompletableDeferred

/** A pairing with the owner [id]. Its tokens are made up. */
internal fun testPairing(id: String) =
    SavedPairing("access", "refresh", "device", "user", "", "", "", 0, "none", "gadget-123abc", pairingId = id)

/** A session that was never opened. */
internal fun closedSession() = LinkSession("localhost", "vm", "token", MuseRoomsRuntime.buildDeviceDescription("test"))

/** A control link that is what the test says. */
internal class FakeControlLink : ControlLink {
    var asked = 0
    var retries = 0
    var open: OwnedControlSession? = null
    override val control: OwnedControlSession? get() { asked++; return open }
    override fun retryNow() { retries++ }
}

/**
 * A session that counts as open for as long as [open] says so. There is no connection behind it, so whatever is sent
 * over it fails before it leaves the device. The SDK opens one only to a real Muse, so its two marks are set here.
 */
internal class OpenSession(vm: String = "vm", noiseUrl: String? = null) {
    @Volatile var open = true
    val session = LinkSession("localhost", vm, "token", MuseRoomsRuntime.buildDeviceDescription("test"), ownerGuard = { open }, noiseUrlOverride = noiseUrl)

    init {
        fun mark(name: String) = LinkSession::class.java.getDeclaredField(name).apply { isAccessible = true }
        mark("transportActive").setBoolean(session, true)
        @Suppress("UNCHECKED_CAST") (mark("transportReady").get(session) as CompletableDeferred<Unit>).complete(Unit)
        check(session.isReadyAndOpen)
    }
}
