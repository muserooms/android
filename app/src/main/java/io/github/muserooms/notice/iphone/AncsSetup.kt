package io.github.muserooms.notice.iphone

/**
 * The steps from a connection to its first notice, one after the other as GATT wants them: bigger packets, the services,
 * and the two subscriptions. Tries again what a phone or the stack is known to refuse at first.
 */
internal class AncsSetup(private val clock: AncsClock, private val link: Link) {
    /** The link these steps are for. */
    interface Link {
        /** The connection now, or null. */
        val gatt: AncsGatt?
        var phase: AncsLink.Phase
        fun note(what: String)
        /** The last subscription is about to be written: the phone may list what it has at once. */
        fun begins()
        /** Every subscription is in place. */
        fun reads()
        /** The phone offers no notices over this connection. */
        fun offersNone()
        /** It did not work: close, and try again after a while. */
        fun dropped()
    }

    private var discovering = false
    /** Whether this connection already read its services afresh. */
    private var refreshed = false
    /** Subscriptions still to write. */
    private val subscriptions = ArrayDeque<AncsGatt.Subscription>()
    private var subscribeTries = 0

    /** The connection is gone. */
    fun reset() {
        clock.cancel(stalled)
        discovering = false
        subscribeTries = 0
        refreshed = false
        subscriptions.clear()
    }

    fun connected(g: AncsGatt) {
        link.note("connected"); link.phase = AncsLink.Phase.CONNECTED
        // Before the first step: that one may end the connection at once, and this with it.
        clock.after(SETUP_WAIT_MS, stalled)
        // Bigger packets first; the answer does not always come, so read the services anyway soon.
        if (!g.requestMtu(MTU)) discover(g, "no mtu")
        else clock.after(MTU_WAIT_MS) { if (g === link.gatt && !discovering) discover(g, "mtu unanswered") }
    }

    fun mtuChanged(g: AncsGatt, mtu: Int) { if (!discovering) discover(g, "mtu $mtu") }

    private fun discover(g: AncsGatt, why: String) {
        discovering = true
        link.note("reading services ($why)")
        if (!g.discoverServices()) { link.note("could not read services"); link.dropped() }
    }

    fun servicesRead(g: AncsGatt) {
        val offered = g.subscriptions()
        if (offered.isNullOrEmpty()) {
            // The services may be an old copy: read them afresh once before deciding.
            if (!refreshed && g.refresh()) {
                refreshed = true
                link.note("no notice service")
                clock.after(REFRESH_WAIT_MS) { if (g === link.gatt) discover(g, "again") }
            } else link.offersNone()
            return
        }
        subscriptions.addAll(offered)
        link.note("subscribing"); link.phase = AncsLink.Phase.SUBSCRIBING
        subscribeNext()
    }

    private fun subscribeNext() {
        if (subscriptions.size == 1) link.begins()
        val s = subscriptions.removeFirstOrNull() ?: run { clock.cancel(stalled); return link.reads() }
        subscribe(s)
    }

    private fun subscribe(s: AncsGatt.Subscription) { if (!s.write()) link.dropped() }

    /** The phone answered the write of [s] with [status]. */
    fun subscribed(g: AncsGatt, s: AncsGatt.Subscription, status: Int) {
        if (status in OLD_TABLE && !refreshed && g.refresh()) {
            // The stack may have kept an old table of the phone's services, as after the phone restarts:
            // drop it and read them again.
            refreshed = true
            subscriptions.clear()
            subscribeTries = 0
            link.note("old service table; reading services again")
            clock.after(REFRESH_WAIT_MS) { if (g === link.gatt) discover(g, "fresh table") }
        } else if (status != GATT_SUCCESS) {
            // Right after connecting, iOS can refuse while the link is still being encrypted:
            // try the same subscription again a little later before giving up.
            if (subscribeTries < SUBSCRIBE_TRIES) {
                subscribeTries++
                link.note("subscription refused ($status); trying again")
                clock.after(SUBSCRIBE_WAIT_MS) { if (g === link.gatt) subscribe(s) }
            } else {
                // iOS keeps refusing until "Share System Notifications" is on for this device.
                link.note("the phone does not share notifications ($status)")
                link.dropped()
            }
        } else { subscribeTries = 0; subscribeNext() }
    }

    /** Connected, but the notices never started: start over. */
    private val stalled = Runnable {
        if (link.gatt != null && link.phase != AncsLink.Phase.READING) {
            link.note("setup stalled at ${link.phase}; starting over")
            link.dropped()
        }
    }

    private companion object {
        const val MTU = 185
        const val MTU_WAIT_MS = 3_000L
        /** After a refresh the stack needs a moment. */
        const val REFRESH_WAIT_MS = 600L
        const val SETUP_WAIT_MS = 30_000L
        const val SUBSCRIBE_TRIES = 3
        const val SUBSCRIBE_WAIT_MS = 2_000L
        const val GATT_SUCCESS = 0
        /** ATT "invalid handle": the characteristic is not where the cached table says. */
        const val GATT_INVALID_HANDLE = 1
        /** Also what the phone says when it does not share its notifications. */
        const val GATT_WRITE_NOT_PERMITTED = 3
        /** Answers to a write that went to the wrong place, when the table of services is old. */
        val OLD_TABLE = setOf(GATT_INVALID_HANDLE, GATT_WRITE_NOT_PERMITTED)
    }
}
