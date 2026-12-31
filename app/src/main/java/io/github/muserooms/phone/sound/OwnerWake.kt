package io.github.muserooms.phone.sound

import io.github.muserooms.muse.rtc.Pcm16To24
import io.github.muserooms.voice.WakeEar
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.math.sqrt

/** Listens to both ends of a phone call, in blocks at [CallSound.RATE]. Never waits. */
internal interface CallEar : Closeable {
    /** From the microphone: the owner, and the caller out of the speaker. */
    fun room(samples: ShortArray)
    /** From the phone, before the speaker has it. */
    fun caller(samples: ShortArray)
}

/** Looks for the wake word in 24 kHz sound. */
internal interface WakeScorer {
    /** True when it is there. */
    fun feed(pcm24k: ShortArray): Boolean
    /** The best score since the last time this was asked, 0 to 1. */
    fun best(): Float
}

/**
 * The wake word in a phone call, "Hey Muse" or the owner's own, from the owner. The caller comes out of the speaker beside the microphone, so what
 * they say is looked at too, as it comes from the phone: the word they just said is not the owner's.
 * [caller] and [room] may each have a thread of their own.
 *
 * This only decides when the call is held. That the caller cannot ask Muse for anything comes from the hold: they
 * are not played while Muse listens ([CallVoice.held]).
 */
internal class OwnerWake(
    private val room: WakeScorer,
    private val caller: WakeScorer,
    /** Returns once the caller's sound up to this time has been looked at. */
    private val callerHeard: (Long) -> Unit = {},
    private val onWake: () -> Unit,
) {
    private val roomTo24k = To24k()
    private val callerTo24k = To24k()
    @Volatile private var callerSaidAt = Long.MIN_VALUE / 2

    /** The best scores, for the log. */
    var roomBest = 0f; private set
    @Volatile var callerBest = 0f; private set

    fun caller(samples: ShortArray, now: Long) {
        val said = caller.feed(callerTo24k.convert(samples))
        val score = caller.best()
        callerBest = maxOf(callerBest, score)
        if (said || score >= MAYBE) callerSaidAt = now
    }

    fun room(samples: ShortArray, now: Long) {
        val said = room.feed(roomTo24k.convert(samples))
        roomBest = maxOf(roomBest, room.best())
        if (!said) return
        callerHeard(now)
        if (now - callerSaidAt > ECHO_MS) onWake()
    }

    fun forgetBest() { roomBest = 0f; callerBest = 0f }

    private class To24k {
        private val filter = Pcm16To24()
        fun convert(samples: ShortArray): ShortArray {
            val bytes = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            bytes.asShortBuffer().put(samples)
            val out = filter.feed(bytes.array())
            return ShortArray(out.size / 2).also { ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(it) }
        }
    }

    companion object {
        /** Far below what wakes Muse: the clean sound from the phone scores higher than its echo in the room. */
        const val MAYBE = 0.1f
        /** From the phone through the speaker, the room and the microphone, and to the end of the word. */
        const val ECHO_MS = 3_000L
    }
}

/**
 * [OwnerWake] on threads of its own, one for each end: the call's sound must not wait for the detectors, and the
 * owner's own word takes up to half of a processor core for each. [open] gives a detector of the word in use.
 */
internal class OwnerWakeEar(private val open: () -> WakeEar, private val onWake: () -> Unit, private val log: (String) -> Unit) : CallEar {
    private class Block(val samples: ShortArray, val at: Long)

    private class Scorer(private val detector: WakeEar) : WakeScorer, Closeable by detector {
        override fun feed(pcm24k: ShortArray) = detector.feed(pcm24k, pcm24k.size).also { if (it) { taken = detector.takePeakScore(); detector.reset() } }
        private var taken = 0f
        override fun best() = maxOf(taken, detector.takePeakScore()).also { taken = 0f }
    }

    private val fromRoom = LinkedBlockingQueue<Block>(MAX_WAITING)
    private val fromCaller = LinkedBlockingQueue<Block>(MAX_WAITING)
    /** The caller's sound is looked at up to here. */
    @Volatile private var callerDone = 0L
    @Volatile private var closed = false
    @Volatile private var lost = 0

    init {
        thread(name = "call-wake") {
            try {
                Scorer(open()).use { room ->
                    Scorer(open()).use { caller ->
                        val wake = OwnerWake(room, caller, ::awaitCaller) { if (!closed) onWake() }
                        val other = thread(name = "call-wake-caller") { listenToCaller(wake) }
                        try { listenToRoom(wake) } finally { closed = true; other.join() }
                    }
                }
            } catch (e: Exception) {
                log("no wake word in this call: ${e.message}")
            }
        }
    }

    private fun listenToCaller(wake: OwnerWake) {
        try {
            while (!closed) fromCaller.poll(200, TimeUnit.MILLISECONDS)?.let { wake.caller(it.samples, it.at); callerDone = it.at }
        } catch (e: Exception) {
            // Without this side the caller could put the call on hold.
            closed = true
            log("no wake word any more in this call: ${e.message}")
        }
    }

    /** Nothing waits while the caller's end is silent on the line, so not for long. */
    private fun awaitCaller(until: Long) {
        val end = now() + CALLER_WAIT_MS
        while (!closed && callerDone < until && fromCaller.isNotEmpty() && now() < end) Thread.sleep(10)
    }

    private fun listenToRoom(wake: OwnerWake) {
        log("listening for the wake word in the call")
        var toldAt = now()
        var loudest = 0.0
        while (!closed) {
            fromRoom.poll(200, TimeUnit.MILLISECONDS)?.let { loudest = maxOf(loudest, rms(it.samples)); wake.room(it.samples, it.at) }
            if (now() - toldAt < TELL_MS) continue
            // Scores and loudness only: why the word was not taken, without a word of the call.
            log("call wake: room %.2f, caller %.2f, room rms up to %.0f, %d lost, %d and %d waiting"
                .format(Locale.ROOT, wake.roomBest, wake.callerBest, loudest, lost, fromRoom.size, fromCaller.size))
            wake.forgetBest()
            loudest = 0.0
            toldAt = now()
        }
    }

    override fun room(samples: ShortArray) = add(fromRoom, samples)
    override fun caller(samples: ShortArray) = add(fromCaller, samples)
    override fun close() { closed = true }

    private fun add(queue: LinkedBlockingQueue<Block>, samples: ShortArray) {
        if (!queue.offer(Block(samples, now()))) lost++
    }

    private fun now() = System.nanoTime() / 1_000_000
    private fun rms(s: ShortArray) = if (s.isEmpty()) 0.0 else sqrt(s.sumOf { it.toDouble() * it } / s.size)

    private companion object {
        /** About three seconds, while the detectors load. */
        const val MAX_WAITING = 200
        const val TELL_MS = 5_000L
        const val CALLER_WAIT_MS = 500L
    }
}
