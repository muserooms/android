package io.github.muserooms.update

import io.github.muserooms.base.tried
import java.io.IOException
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.delay

/** Checks for a newer release a few minutes after the start and then every six hours, and installs one at the hour the owner set, once a day. */
internal class AutoUpdate(private val room: Room, private val pause: suspend (Long) -> Unit = ::delay) {
    interface Room {
        /** The hour to install at, or [UpdateTimes.OFF]. */
        val hour: Int
        /** The day of the last install by itself, as [LocalDateTime.toLocalDate] writes it. */
        var doneDay: String?
        fun now(): LocalDateTime
        /** Epoch ms. */
        fun clock(): Long
        /** In ms, not set back or forth by the time of day. */
        fun elapsed(): Long
        suspend fun check()
        suspend fun update()
        fun note(text: String)
    }

    private var lastCheck = 0L
    /** After a failure, such as no network for a moment, it is not left for six hours or a day. */
    private var holdUntil = 0L

    suspend fun run() {
        pause(FIRST_CHECK_MS)
        while (true) {
            look()
            pause(TICK_MS)
        }
    }

    private suspend fun look() {
        val now = room.clock()
        val held = room.elapsed() < holdUntil
        if (!held && now - lastCheck >= CHECK_EVERY_MS) {
            if (tried { room.check() }.isSuccess) lastCheck = now else hold()
        }
        val time = room.now()
        val today = time.toLocalDate().toString()
        if (held || !due(room.hour, time.toLocalTime(), room.doneDay, today)) return
        room.doneDay = today
        tried { room.update() }.onFailure {
            room.note("update failed: ${it.message}")
            // Not done today: once more while the hour lasts.
            if (it is IOException) {
                room.doneDay = null
                hold()
            }
        }
    }

    private fun hold() { holdUntil = room.elapsed() + RETRY_MS }

    companion object {
        const val FIRST_CHECK_MS = 3 * 60_000L
        private const val CHECK_EVERY_MS = 6 * 60 * 60_000L
        private const val TICK_MS = 60_000L
        private const val RETRY_MS = 10 * 60_000L

        /** True in the set hour, once a day. */
        fun due(hour: Int, now: LocalTime, lastDay: String?, today: String): Boolean =
            hour in 0..23 && now.hour == hour && lastDay != today
    }
}
