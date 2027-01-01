package io.github.muserooms.notice.iphone

/**
 * The phone's notification service as [AncsLink] sees it, without Android's Bluetooth classes: [AncsBluetooth] on the
 * device, a made-up phone in tests. All of it is used on one thread, the main one on the device.
 */
internal fun interface AncsPhone {
    /**
     * Starts to connect and reports to [events]; null when Bluetooth does not take it. [overLe] picks the radio;
     * [whenSeen] waits for the phone to show itself, however long that takes.
     */
    fun connect(overLe: Boolean, whenSeen: Boolean, events: AncsEvents): AncsGatt?
}

/** One GATT connection to the phone, from the first try to connect until [close]. */
internal interface AncsGatt {
    /** Asks for bigger packets; whether the stack took it. The answer does not always come. */
    fun requestMtu(mtu: Int): Boolean
    fun discoverServices(): Boolean
    /** Drops the cached services so the next read is live. */
    fun refresh(): Boolean
    /** What to subscribe to, in order, or null when the phone offers no notification service. */
    fun subscriptions(): List<Subscription>?
    /** Where commands are written, or null when it is gone. */
    fun controlPoint(): ControlPoint?
    fun close()

    fun interface Subscription {
        /** Whether the stack took the write. */
        fun write(): Boolean
    }

    fun interface ControlPoint {
        /** Whether the stack took the write. */
        fun write(command: ByteArray): Boolean
    }
}

/** What a connection reports. It may still do so after it was closed: the receiver compares the [AncsGatt]. */
internal interface AncsEvents {
    fun onConnection(g: AncsGatt, connected: Boolean, status: Int)
    fun onMtu(g: AncsGatt, mtu: Int)
    fun onServices(g: AncsGatt)
    fun onSubscribed(g: AncsGatt, subscription: AncsGatt.Subscription, status: Int)
    fun onCommandWritten(g: AncsGatt)
    /** An event on the Notification Source. */
    fun onNotification(g: AncsGatt, value: ByteArray)
    /** A part of an answer on the Data Source. */
    fun onData(g: AncsGatt, value: ByteArray)
}

/** Time, and steps to run later on the same thread: a Handler on the device, a list in tests. */
internal interface AncsClock {
    /** In ms, not set back or forth by the time of day. */
    fun now(): Long
    fun after(ms: Long, step: Runnable)
    /** Drops every [step] still to run. */
    fun cancel(step: Runnable)
}
