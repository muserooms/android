package io.github.muserooms.notice

import io.github.muserooms.phone.PhoneCalls
import java.time.LocalDateTime

/**
 * Keeps a connection to the set phone's notification service while the phone is connected: opens it on the radio that
 * [AncsRadio] picks, has [AncsSetup] take it to the first notice, and starts over when it breaks. What the phone says
 * goes to [AncsRouter], whose questions go out through [AncsAsks]. A phone without the service (an Android phone) is
 * asked again now and then. Not thread-safe: call it from the thread of [clock].
 */
internal class AncsLink(
    /** The phone at an address, or null when Bluetooth has none. */
    private val phoneAt: (String) -> AncsPhone?,
    private val clock: AncsClock,
    leUp: () -> Boolean,
    /** For the log and dumpsys: never a name or a message. */
    private val note: (String) -> Unit,
    /** The phone shares its notifications. */
    private val onShared: () -> Unit,
    onCalls: (PhoneCalls) -> Unit,
    onNews: (PhoneNotice) -> Unit,
    onGone: (Int) -> Unit,
    onCallSeen: (PhoneNotice) -> Unit,
    wantsNews: () -> Boolean,
    timeOfDay: () -> LocalDateTime = LocalDateTime::now,
) {
    /** Where the link stands, for dumpsys and the watchdogs. */
    enum class Phase(private val text: String) {
        IDLE("idle"), CONNECTING("connecting"), CONNECTED("connected"), SUBSCRIBING("subscribing"),
        READING("reading"), RETRY("waiting to retry"), NO_SERVICE("no notice service");
        override fun toString() = text
    }

    /** From any thread. */
    @Volatile var phase = Phase.IDLE
        private set
    private var address: String? = null
    private var gatt: AncsGatt? = null
    /** The phone offered no notices on either radio. */
    private var unsupported = false
    private val radio = AncsRadio(leUp)
    private val answer = Ancs.Answer()
    private val asks = AncsAsks(clock, { gatt }, note, onUnanswered = answer::reset)
    private val router = AncsRouter(
        ask = asks::add,
        later = { ms, step -> clock.after(ms, step) },
        onCalls = { calls ->
            note(when { calls.ringing != null -> "call ringing"; calls.talking -> "call going on"; else -> "no call" })
            onCalls(calls)
        },
        onNews = onNews, onGone = onGone, onCallSeen = onCallSeen, wantsNews = wantsNews, clock = timeOfDay,
    )

    private val setup = AncsSetup(clock, object : AncsSetup.Link {
        override val gatt get() = this@AncsLink.gatt
        override var phase
            get() = this@AncsLink.phase
            set(value) { this@AncsLink.phase = value }
        override fun note(what: String) = this@AncsLink.note(what)
        override fun begins() = router.begin()
        override fun reads() {
            note("reading notices"); phase = Phase.READING
            radio.retrySoon()
            onShared()
        }
        override fun offersNone() = this@AncsLink.offersNone()
        override fun dropped() = this@AncsLink.dropped()
    })

    /** The set phone and whether it is connected now. */
    fun follow(phone: String?, connected: Boolean) {
        val target = phone?.uppercase()?.takeIf { connected }
        if (target == address && gatt != null) return
        if (target != address) unsupported = false
        // Another phone, or none: nothing of this one stays.
        close(mayReturn = target != null && target == address)
        address = target
        radio.planClassic()
        radio.retrySoon()
        if (target == null) phase = Phase.IDLE
        else if (!unsupported) open()
        // Still no notice service on this phone: keep asking now and then.
        else clock.after(UNSUPPORTED_RETRY_MS, retryUnsupported)
    }

    /**
     * The phone's LE link came up or went down. An iPhone gives its notices over one link at a time: with LE up it closes
     * the other and refuses it from then on. So they move along at once.
     */
    fun leLinkChanged() {
        if (address == null || unsupported || (gatt != null && radio.fits)) return
        note(if (radio.leIsUp) "the phone is on LE; moving there" else "the phone left LE; moving back")
        close()
        radio.planClassic()
        radio.retrySoon()
        open()
    }

    private fun open() {
        val phone = phoneAt(address ?: return) ?: return
        radio.choose()
        note(if (radio.overLe) "connecting over LE" else "connecting"); phase = Phase.CONNECTING
        gatt = phone.connect(radio.overLe, radio.whenSeen, events)
        clock.cancel(noAnswer)
        if (gatt == null) {
            note("Bluetooth did not take the connection")
            dropped()
            return
        }
        clock.after(radio.answerMs, noAnswer)
    }

    private fun close(mayReturn: Boolean = true) {
        setup.reset()
        asks.reset()
        clock.cancel(reopen)
        clock.cancel(noAnswer)
        clock.cancel(retryUnsupported)
        gatt?.close()
        gatt = null
        answer.reset()
        router.reset(mayReturn)
    }

    private fun dropped() {
        close()
        radio.planClassic()
        phase = Phase.RETRY
        if (address == null || unsupported) return
        clock.after(radio.nextRetryMs(), reopen)
    }

    private fun offersNone() {
        if (!radio.overLe) {
            note("no notice service here; trying LE")
            close()
            radio.planLe()
            open()
            return
        }
        // Not an iPhone, or it shares no notifications yet: try again now and then.
        note("the phone offers no notices")
        unsupported = true
        phase = Phase.NO_SERVICE
        close()
        clock.after(UNSUPPORTED_RETRY_MS, retryUnsupported)
    }

    private val reopen = Runnable { if (address != null && gatt == null && !unsupported) open() }

    /** Still not connected after a long while: start over. */
    private val noAnswer = Runnable {
        if (gatt != null && phase == Phase.CONNECTING) {
            note("no answer")
            close()
            radio.planOther()
            open()
        }
    }

    private val retryUnsupported = Runnable {
        if (address != null && gatt == null && unsupported) { unsupported = false; radio.planClassic(); open() }
    }

    /** What the connection reports. One that was closed may still have something to say: it is not heard. */
    private val events = object : AncsEvents {
        override fun onConnection(g: AncsGatt, connected: Boolean, status: Int) {
            if (g !== gatt) return
            if (connected) {
                clock.cancel(noAnswer)
                setup.connected(g)
            } else {
                note("link closed ($status)")
                dropped()
            }
        }

        override fun onMtu(g: AncsGatt, mtu: Int) { if (g === gatt) setup.mtuChanged(g, mtu) }
        override fun onServices(g: AncsGatt) { if (g === gatt) setup.servicesRead(g) }
        override fun onSubscribed(g: AncsGatt, subscription: AncsGatt.Subscription, status: Int) {
            if (g === gatt) setup.subscribed(g, subscription, status)
        }
        override fun onCommandWritten(g: AncsGatt) { if (g === gatt) asks.written(g) }
        override fun onNotification(g: AncsGatt, value: ByteArray) { if (g === gatt) Ancs.event(value)?.let(router::onEvent) }
        override fun onData(g: AncsGatt, value: ByteArray) { if (g === gatt) answer.add(value, clock.now())?.let(router::onReply) }
    }

    private companion object {
        /** A phone that showed no notice service is asked again this often. */
        const val UNSUPPORTED_RETRY_MS = 600_000L
    }
}
