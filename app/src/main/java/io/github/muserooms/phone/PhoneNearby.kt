package io.github.muserooms.phone

import android.os.SystemClock
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.MuseReads
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.phone.nearby.Nearness
import io.github.muserooms.sensor.OwnerSeen
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

/** Tells Muse whether the owner is near the Echo Show, going by their iPhone. */
internal class PhoneNearby(private val phone: () -> AskedPhone) {
    private val nearness = Nearness()
    private val measuring = Mutex()

    /** The answer to phone.nearby. */
    suspend fun tell(gate: MuseReadGate): JSONObject {
        if (phone().address == null)
            throw CommandFailure("unavailable", "No phone is set on this Echo Show. The owner sets it in 設定, スマホ連携.")
        gate.pass(MuseReads.NEARBY)
        return look().let { answer(it.found, it.connected) }
    }

    /** What was measured: [found] is null when the signal could not be read. */
    data class Look(val found: Nearness.Found?, val connected: Boolean) {
        /** In the word phone.nearby uses. */
        val owner: String get() = found?.place?.name?.lowercase() ?: if (connected) "unknown" else "away"
    }

    /** For the log of the sensors; null when no phone is set. */
    suspend fun seen(): OwnerSeen? {
        if (phone().address == null) return null
        return look().let { OwnerSeen(it.owner, it.found?.dbm) }
    }

    /** Measures, in about 5 s, or some more when the iPhone has to be called first. For the device itself: Muse goes through the owner's yes. */
    suspend fun look(pause: suspend (Long) -> Unit = ::delay): Look {
        val phone = phone()
        if (!phone.connected) return Look(null, false)
        return measuring.withLock {
            phone.reach()
            val readings = mutableListOf<Int>()
            for (i in 1..Nearness.READINGS) {
                // Without its signal there is nothing to wait for.
                readings += phone.readSignal() ?: break
                if (i < Nearness.READINGS) pause(APART_MS)
            }
            Look(nearness.of(readings, SystemClock.elapsedRealtime()), phone.connected)
        }
    }

    companion object {
        private const val APART_MS = 900L

        fun answer(found: Nearness.Found?, connected: Boolean): JSONObject = when {
            found != null -> JSONObject().put("owner", found.place.name.lowercase()).put("distance", when (found.place) {
                Nearness.Place.BESIDE -> "within about 1 m"
                Nearness.Place.NEAR -> "within about 5 m, and it may be right beside"
                Nearness.Place.FARTHER -> "beyond about 5 m, or behind a wall or door"
            }).put("signal_dbm", found.dbm)
            connected -> JSONObject().put("owner", "unknown")
                .put("note", "Their iPhone is connected by Bluetooth, so it is in range, but its signal cannot be read now.")
            else -> JSONObject().put("owner", "away")
                .put("note", "Their iPhone is out of range, or its Bluetooth is off.")
        }
    }
}
