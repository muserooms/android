package io.github.muserooms.notice.iphone

import io.github.muserooms.phone.calls.PhoneCallList
import io.github.muserooms.state.PhoneCalls
import java.time.LocalDateTime

/** Bytes as in Apple's documents: numbers as they are, text as ASCII. */
internal fun bytes(vararg parts: Any): ByteArray = parts.fold(ByteArray(0)) { all, p ->
    all + when (p) {
        is Int -> byteArrayOf(p.toByte())
        is String -> p.toByteArray(Charsets.US_ASCII)
        else -> p as ByteArray
    }
}

/** Time that only passes when the test says so; steps run in their order, at their moment. */
internal class FakeAncsClock : AncsClock {
    private class Step(val at: Long, val run: Runnable)
    private val steps = mutableListOf<Step>()
    private var now = 0L

    override fun now() = now
    override fun after(ms: Long, step: Runnable) { steps += Step(now + ms, step) }
    override fun cancel(step: Runnable) { steps.removeAll { it.run === step } }

    fun pass(ms: Long) {
        val end = now + ms
        while (true) {
            // The first of those for the same moment, as a Handler does it.
            val next = steps.filter { it.at <= end }.minByOrNull { it.at } ?: break
            steps.remove(next)
            now = next.at
            next.run.run()
        }
        now = end
    }
}

/** One connection to [FakePhone], and what was done with it, in order. */
internal class FakeAncsGatt(val overLe: Boolean, val whenSeen: Boolean, val events: AncsEvents, private val phone: FakePhone) : AncsGatt {
    val done = mutableListOf<String>()
    /** Commands the phone got. */
    val commands = mutableListOf<ByteArray>()
    var closed = false

    private inner class Source(val name: String) : AncsGatt.Subscription {
        override fun write(): Boolean { done += "subscribe $name"; writing = this; return true }
    }
    /** The subscription written last. */
    private var writing: Source? = null
    private val sources = listOf(Source("data"), Source("notifications"))

    override fun requestMtu(mtu: Int): Boolean { done += "mtu $mtu"; return phone.takesMtu }
    override fun discoverServices(): Boolean { done += "discover"; return phone.readsServices }
    override fun refresh(): Boolean { done += "refresh"; return true }
    override fun subscriptions(): List<AncsGatt.Subscription>? = if (phone.offers(overLe)) sources else null
    override fun controlPoint() = AncsGatt.ControlPoint { command ->
        if (phone.busy) false else if (phone.busyFor > 0) { phone.busyFor--; false } else { commands += command; true }
    }
    override fun close() { closed = true }

    // What the phone does.
    fun connects() = events.onConnection(this, true, 0)
    fun breaks(status: Int = 19) = events.onConnection(this, false, status)
    fun givesMtu(mtu: Int = 185) = events.onMtu(this, mtu)
    fun givesServices() = events.onServices(this)
    /** Answers the subscription that was written last. */
    fun answersSubscription(status: Int = 0) = events.onSubscribed(this, writing!!, status)
    fun confirmsCommand() = events.onCommandWritten(this)
    fun notifies(vararg parts: Any) = events.onNotification(this, bytes(*parts))
    fun answers(vararg parts: Any) = events.onData(this, bytes(*parts))

    /** All the steps from a new connection to the first notice, answered well. */
    fun becomesReady() {
        connects(); givesMtu(); givesServices(); answersSubscription(); answersSubscription()
    }
}

/** A phone near the Echo Show; an iPhone unless told otherwise. */
internal class FakePhone : AncsPhone {
    val links = mutableListOf<FakeAncsGatt>()
    val link get() = links.last()
    var offers: (overLe: Boolean) -> Boolean = { true }
    var takesMtu = true
    var readsServices = true
    /** So many connections Bluetooth does not take. */
    var refusesFor = 0
    /** So many writes of a command the stack will not take. */
    var busyFor = 0
    /** It takes none for now. */
    var busy = false

    override fun connect(overLe: Boolean, whenSeen: Boolean, events: AncsEvents) =
        if (refusesFor > 0) { refusesFor--; null } else FakeAncsGatt(overLe, whenSeen, events, this).also { links += it }
}

/** [AncsLink] with a made-up phone, and what the rest of the app gets from it. */
internal class AncsBench {
    val clock = FakeAncsClock()
    val phone = FakePhone()
    var leUp = false
    var bluetooth = true
    val asked = mutableListOf<String>()
    val notes = mutableListOf<String>()
    val calls = mutableListOf<PhoneCalls>()
    val news = mutableListOf<PhoneNotice>()
    val gone = mutableListOf<Int>()
    var shared = 0
    private val start = LocalDateTime.of(2026, 12, 28, 9, 0, 0)

    val link = AncsLink(
        phoneAt = { asked += it; phone.takeIf { bluetooth } },
        clock = clock, leUp = { leUp }, note = { notes += it }, onShared = { shared++ },
        calls = PhoneCallList { calls += it }, onNews = { news += it }, onGone = { gone += it }, onCallSeen = {},
        wantsNews = { true }, timeOfDay = { start.plusNanos(clock.now() * 1_000_000) },
    )

    fun phoneComes() = link.follow(ADDRESS, true)
    fun phoneLeaves() = link.follow(ADDRESS, false)
    fun leChanges(up: Boolean) { leUp = up; link.leLinkChanged() }

    /** The iPhone is here and gives its notices. */
    fun ready(): FakeAncsGatt {
        phoneComes()
        phone.link.becomesReady()
        return phone.link
    }

    companion object { const val ADDRESS = "00:11:22:AA:BB:CC" }
}
