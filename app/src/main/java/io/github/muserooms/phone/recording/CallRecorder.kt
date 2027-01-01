package io.github.muserooms.phone.recording

import io.github.muserooms.phone.sound.CallSound
import io.github.muserooms.phone.sound.CallTape
import io.github.muserooms.phone.sound.TapeMix
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Writes a call into [recordings] as Ogg Opus, in parts small enough to send. A part is made in memory, so nothing
 * unencrypted reaches the storage. What there is of it is kept every [DRAFT_SAMPLES], encrypted too, in case the app
 * is killed. Works on a thread of its own.
 */
internal class CallRecorder(
    private val recordings: CallRecordings,
    private val log: (String) -> Unit,
    private val newPart: () -> Part = ::OggPart,
    /** It stopped by itself. */
    private val onLost: () -> Unit,
) : CallTape {
    /** One part of a call, on its way to a file. */
    interface Part : AutoCloseable {
        fun write(samples: ShortArray)
        /** The file as it is now; more can be written then. */
        fun soFar(): ByteArray
        /** The whole file; nothing can be written then. */
        fun finish(): ByteArray
    }

    private val mix = TapeMix()
    private val blocks = LinkedBlockingQueue<ShortArray>(MAX_WAITING)
    @Volatile private var closed = false
    @Volatile override var broken = false
        private set

    init {
        thread(name = "call-tape") {
            val started = System.currentTimeMillis()
            recordings.began(started)
            try { write(started) } catch (e: Exception) {
                log("the call is not recorded: ${e.message}")
                broken = true
            } finally {
                recordings.ended(started)
            }
            if (!closed) { broken = true; onLost() }
        }
    }

    override fun caller(samples: ShortArray) { if (!closed) mix.caller(samples) }
    override fun room(samples: ShortArray) { if (!closed) blocks.offer(mix.room(samples)) }
    override fun close() { closed = true }

    private fun write(started: Long) {
        var part = 0
        while (part < MOST_PARTS && !(closed && blocks.isEmpty())) {
            newPart().use { out ->
                val samples = fill(out) { soFar -> keepDraft(started, part, soFar, out) }
                // The call can end right where a part did: there is nothing in the next one then.
                if (samples > 0) recordings.save(started, part, (samples / CallSound.RATE).toInt(), out.finish())
            }
            part++
        }
        log("the call is recorded, $part parts")
    }

    /** A recording goes on without its draft. */
    private fun keepDraft(started: Long, part: Int, samples: Long, out: Part) {
        try { recordings.draft(started, part, (samples / CallSound.RATE).toInt(), out.soFar()) }
        catch (e: Exception) { log("no draft of the recording: ${e.message}") }
    }

    /** Fills one part; returns how many samples it has. */
    private fun fill(out: Part, onDraft: (Long) -> Unit): Long {
        var samples = 0L
        var nextDraft = DRAFT_SAMPLES
        while (samples < PART_SAMPLES) {
            val block = blocks.poll(200, TimeUnit.MILLISECONDS) ?: if (closed) break else continue
            out.write(block)
            samples += block.size
            if (samples >= nextDraft && samples < PART_SAMPLES) {
                nextDraft += DRAFT_SAMPLES
                onDraft(samples)
            }
        }
        return samples
    }

    private companion object {
        /** Six seconds. */
        const val MAX_WAITING = 300
        /** Eight minutes: with room to spare under the 2 MiB a message may carry. */
        const val PART_SAMPLES = CallSound.RATE * 60L * 8
        /** Half a minute: what a killed app may lose. */
        const val DRAFT_SAMPLES = CallSound.RATE * 30L
        /** 64 minutes. */
        const val MOST_PARTS = 8
    }
}
