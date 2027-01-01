package io.github.muserooms.notice.iphone

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import io.github.muserooms.notice.PhoneNotices

/**
 * Keeps a link to the set phone while it is connected, and reports what an iPhone says: its calls
 * ([calls]), and, while [wantsNews], each new notification
 * ([onNews]) and its removal ([onGone]); [AncsRouter] decides what they mean. A phone without ANCS
 * (an Android phone) is asked again now and then. Names and messages never go to the log.
 *
 * This puts the parts on the device: [AncsLink] keeps the connection, [AncsBluetooth] does the Bluetooth.
 */
internal class AncsClient(
    context: Context,
    calls: AncsCalls,
    onNews: (PhoneNotice) -> Unit = {},
    onGone: (Int) -> Unit = {},
    /** Everything the phone said about a call, to keep. */
    onCallSeen: (PhoneNotice) -> Unit = {},
    wantsNews: () -> Boolean = { false },
    /** Whether the phone has an LE link now. */
    leUp: () -> Boolean = { false },
) {
    private val main = Handler(Looper.getMainLooper())
    /** The last few things that happened, for dumpsys: the log drops lines when the app logs a lot. */
    private val events = ArrayDeque<String>()

    private val clock = object : AncsClock {
        override fun now() = SystemClock.elapsedRealtime()
        override fun after(ms: Long, step: Runnable) { main.postDelayed(step, ms) }
        override fun cancel(step: Runnable) = main.removeCallbacks(step)
    }

    private val link = AncsLink(AncsBluetooth(context, main)::phone, clock, leUp, ::note, PhoneNotices::markShared,
        calls, onNews, onGone, onCallSeen, wantsNews)

    /** Never a name or a message. */
    fun note(what: String) {
        Log.i(TAG, what)
        val line = java.time.LocalTime.now().withNano(0).toString() + " " + what
        synchronized(events) { events.addLast(line); while (events.size > 12) events.removeFirst() }
    }

    /** Lines for the service's dumpsys. */
    fun dump(): List<String> = listOf("ancs ${link.phase}") + synchronized(events) { events.map { "  ancs $it" } }

    /** The set phone and whether it is connected now; from any thread. */
    fun follow(phone: String?, connected: Boolean) { main.post { link.follow(phone, connected) } }

    /** The phone's LE link came up or went down; on the main thread. */
    fun onLeLink() = link.leLinkChanged()

    private companion object {
        const val TAG = "MuseRoomsAncs"
    }
}
