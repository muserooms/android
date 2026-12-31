package io.github.muserooms.phone.nearby

/**
 * How near the phone is, from the strength of its Bluetooth LE signal in dBm. Only roughly: held at the Echo Show it was
 * -35 to -33, lying beside it -66 to -50, 3 to 5 m away with nothing but the owner in between -70 to -59, and behind one
 * closed door -79 to -75. For one thread.
 */
internal class Nearness {
    enum class Place { BESIDE, NEAR, FARTHER }

    /** [dbm] is the middle one of the readings. */
    data class Found(val place: Place, val dbm: Int)

    private var last: Place? = null
    private var lastAt = 0L

    /** From readings about a second apart; null when there are too few. [now] in ms. */
    fun of(readings: List<Int>, now: Long): Found? {
        if (readings.size < LEAST) return null
        // One reading swings by 10 dB and more either way while nothing moves.
        val dbm = readings.sorted()[readings.size / 2]
        val before = last.takeIf { now - lastAt < REMEMBER_MS }
        val place = when {
            dbm >= edge(BESIDE_DBM, before?.let { it == Place.BESIDE }) -> Place.BESIDE
            dbm >= edge(NEAR_DBM, before?.let { it != Place.FARTHER }) -> Place.NEAR
            else -> Place.FARTHER
        }
        last = place; lastAt = now
        return Found(place, dbm)
    }

    /** Close to an edge the answer stays on the side it was on a moment ago; [inside] is null when that is not known. */
    private fun edge(dbm: Int, inside: Boolean?) = when (inside) {
        true -> dbm - SLACK_DB
        false -> dbm + SLACK_DB
        null -> dbm
    }

    companion object {
        /** Readings for one answer, and the fewest that do. */
        const val READINGS = 5
        const val LEAST = 3
        private const val BESIDE_DBM = -50
        private const val NEAR_DBM = -72
        private const val SLACK_DB = 2
        private const val REMEMBER_MS = 600_000L
    }
}
