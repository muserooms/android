package io.github.muserooms.phone.sound

import kotlin.concurrent.thread

/** Lets the owner and the caller talk through the Echo Show, between [start] and [stop]. */
internal class CallVoice(
    private val openPipe: () -> CallPipe,
    private val openSpeaker: () -> CallSpeaker,
    private val openMic: () -> CallMic,
    /** The sound could not start, or stopped by itself in the call. */
    private val onLost: () -> Unit = {},
    private val log: (String) -> Unit = {},
    /** Listens to both ends, or null for nobody. */
    private val openEar: () -> CallEar? = { null },
    /** Whether a call is recorded from its start. */
    private val recordsAll: () -> Boolean = { false },
    private val openTape: () -> CallTape? = { null },
) {
    private class Line(val pipe: CallPipe, val speaker: CallSpeaker) {
        @Volatile var ear: CallEar? = null
        private var tape: CallTape? = null
        private var over = false

        /** The call's tape, from the first time it is recorded: one for all of the call. */
        @Synchronized
        fun tape(open: () -> CallTape?): CallTape? {
            if (over) return null
            if (tape?.broken == true) tape = null
            return tape ?: open().also { tape = it }
        }

        @Synchronized
        fun endTape() {
            over = true
            tape?.close()
        }
    }

    @Volatile private var line: Line? = null
    /** The caller does not hear the room. */
    @Volatile var muted = false
    /**
     * The call waits: the caller is neither heard here nor hears the room, and the microphone is free. The call
     * itself goes on.
     */
    @Volatile var held = false

    /** What is said now is recorded. Turned off and on again, the recording goes on in the same tape. */
    @Volatile var recording = false

    val running: Boolean get() = line != null

    /** The next [start] is another call. Else the sound only comes back from the phone: what the owner chose for this call stays. */
    private var newCall = true

    /** The phone has no call any more. */
    @Synchronized
    fun callEnded() { newCall = true }

    @Synchronized
    fun start() {
        if (line != null) return
        if (newCall) {
            newCall = false
            muted = false
            held = false
            recording = recordsAll()
        }
        val opened = mutableListOf<AutoCloseable>()
        val mine = try {
            // The pipe first: callaudio must have its sound device before the speaker starts.
            val pipe = openPipe().also { opened += it }
            Line(pipe, openSpeaker().also { opened += it })
        } catch (e: Exception) {
            opened.forEach { it.close() }
            log("no call sound: ${e.message}")
            onLost()
            return
        }
        line = mine
        thread(name = "call-voice") { listen(mine) }
        thread(name = "call-mic") { speak(mine) }
        log("call sound on")
    }

    @Synchronized
    fun stop() {
        val old = line ?: return
        line = null
        old.pipe.close()  // ends listen(), which closes the speaker; speak() ends with its next block
        log("call sound off")
    }

    private fun speak(mine: Line) {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
        val toPhone = MicToPhone()
        val howl = HowlStop { log("to the phone: $it") }
        while (line === mine) {
            if (held) { Thread.sleep(HELD_LOOK_MS); continue }
            // Opened here: it may take a moment, and the caller should be heard meanwhile.
            val opened = try { openMic() } catch (e: Exception) { ended(mine, "no microphone: ${e.message}"); return }
            opened.use { mic ->
                openEar().use { ear ->
                    mine.ear = ear
                    while (line === mine && !held) {
                        val room = mic.read() ?: run { ended(mine, "the microphone stopped"); return }
                        ear?.room(room)
                        val samples = toPhone.convert(room)
                        howl.pass(samples)
                        if (!muted && !held && line === mine) mine.pipe.write(samples)
                        // What is said while muted is not part of the call.
                        if (recording && !held) mine.tape(openTape)?.room(if (muted) ShortArray(samples.size) else samples)
                    }
                }
            }
        }
    }

    private fun listen(mine: Line) {
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO)
        mine.speaker.use { speaker ->
            val howl = HowlStop { log("from the phone: $it") }
            while (line === mine) {
                val samples = mine.pipe.read() ?: break
                howl.pass(samples)
                if (!held) {
                    mine.ear?.caller(samples.copyOf())
                    if (recording) mine.tape(openTape)?.caller(samples)
                }
                // Silence rather than nothing, so the speaker runs on without a break.
                speaker.play(if (held) ShortArray(samples.size) else samples)
            }
            log(speaker.report)
        }
        mine.endTape()
        ended(mine, "callaudio went away")
    }

    private fun ended(mine: Line, why: String) {
        synchronized(this) {
            if (line !== mine) return  // stopped on purpose, or by the other thread
            log(why)
            stop()
        }
        onLost()
    }

    private companion object {
        const val HELD_LOOK_MS = 20L
    }
}
