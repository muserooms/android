package io.github.muserooms.room

import android.util.Log
import io.github.muserooms.base.SealedFile
import io.github.muserooms.base.oneRound
import java.io.IOException
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Measures every [EVERY_MS] and keeps the last day of it in [file]. [scope] must not run on the main thread: it reads and writes. */
internal class SensorDiary(
    private val file: SealedFile,
    private val scope: CoroutineScope,
    private val source: Source,
    private val pause: suspend (Long) -> Unit = ::delay,
) {
    interface Source {
        /** The owner's switch for the log. */
        val logging: Boolean
        fun clock(): Long
        /** When this app was installed: the clock cannot be right before it. */
        fun installedAt(): Long
        suspend fun measure(): SensorReading?
    }

    private val gate = Mutex()
    private val log = SensorLog()
    private var job: Job? = null

    /** Reads what was kept, then goes on with it. */
    fun start() {
        scope.launch {
            gate.withLock {
                runCatching { file.read() }.recoverCatching { file.read() }
                    .onSuccess { if (it != null) log.load(it, rightNow()) }
                    .onFailure { Log.w(TAG, "log not read: ${it.javaClass.simpleName}") }
            }
            follow()
        }
    }

    /** Measures while the switch is on, and stops when it is off. To be called when the switch changed. */
    @Synchronized
    fun follow() {
        job?.cancel()
        job = if (!source.logging) null else scope.launch {
            val last = gate.withLock { log.readings.lastOrNull()?.at }
            // A restart does not add a reading of its own.
            val sinceLast = last?.let { source.clock() - it } ?: EVERY_MS
            pause((EVERY_MS - sinceLast).coerceIn(FIRST_MS, EVERY_MS))
            while (isActive) {
                oneRound(TAG, "reading the sensors") {
                    // The owner and the light are read first: it takes seconds, and the switch may go off meanwhile.
                    val reading = source.measure()
                    gate.withLock { if (source.logging && reading != null) keep(reading) }
                }
                pause(EVERY_MS)
            }
        }
    }

    /** Throws when it is still on the disk. */
    suspend fun forget() = gate.withLock { log.clear(); if (!file.delete()) throw IOException("the log is still there") }

    /** [part] of the last day, as CSV lines. */
    suspend fun lines(part: SensorLog.Part, zone: ZoneId = ZoneId.systemDefault()): List<String> = gate.withLock {
        rightNow()?.let(log::prune)
        log.lines(part, zone)
    }

    /**
     * The time, or null while the clock is not right: an Echo Show has no battery, so after a power cut it starts at a
     * date long past, until the network tells the time. This app was not there yet at that date.
     */
    private fun rightNow(): Long? = source.clock().takeIf { it >= source.installedAt() }

    private fun keep(reading: SensorReading) {
        // A reading of a wrong time tells nothing, and would push the right ones out.
        if (rightNow() == null) return
        log.add(reading)
        if (file.waiting) runCatching { file.read() }.onSuccess { if (it != null) log.addEarlier(it, reading.at) }
        runCatching { file.write(log.toText()) }.onFailure { Log.w(TAG, "log not saved: ${it.javaClass.simpleName}") }
    }

    companion object {
        private const val TAG = "MuseRoomsSensors"
        const val EVERY_MS = 10 * 60_000L
        /** After a start the links and the screen come up first. */
        const val FIRST_MS = 60_000L
    }
}
