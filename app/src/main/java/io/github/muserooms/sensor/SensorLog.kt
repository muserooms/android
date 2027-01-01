package io.github.muserooms.sensor

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** What the Echo Show measured at one moment. */
internal data class SensorReading(
    /** Epoch ms. */
    val at: Long,
    /** The light around the Echo Show; null when it could not be read. */
    val lux: Int?,
    /** How bright the screen was, in percent. */
    val screen: Int?,
    /** Where the owner was, as [OwnerSeen.place] says it; empty when no phone is set. */
    val owner: String,
    val dbm: Int?,
)

/** Where the owner was found, in the word phone.nearby uses, and how strong their phone's signal was. */
internal class OwnerSeen(val place: String, val dbm: Int?)

/** The readings of the last day, oldest first. For one thread at a time. */
internal class SensorLog {
    private val kept = ArrayDeque<SensorReading>()
    val readings: List<SensorReading> get() = kept.toList()

    fun add(r: SensorReading) {
        kept.addLast(r)
        prune(r.at)
    }

    /** Puts [text], read late, before what came in the meantime. */
    fun addEarlier(text: String, now: Long) {
        val since = kept.toList()
        load(text, now)
        kept.addAll(since)
        prune(now)
    }

    /** Drops what is older than a day, or from after [now]: the clock was set back. */
    fun prune(now: Long) { kept.removeAll { now - it.at !in 0..KEEP_MS } }

    fun clear() = kept.clear()

    /** For the file: a reading a line. */
    fun toText(): String = kept.joinToString("\n") { "${it.at},${it.lux ?: ""},${it.screen ?: ""},${it.owner},${it.dbm ?: ""}" }

    /** [now] is null while the clock is not right yet: then everything stays. */
    fun load(text: String, now: Long?) {
        kept.clear()
        text.lineSequence().mapNotNull(::reading).sortedBy { it.at }.forEach(kept::addLast)
        now?.let(::prune)
    }

    private fun reading(line: String): SensorReading? {
        val v = line.split(",")
        if (v.size != 5) return null
        return SensorReading(v[0].toLongOrNull() ?: return null, v[1].toIntOrNull(), v[2].toIntOrNull(), v[3], v[4].toIntOrNull())
    }

    /** A part of the log that Muse may see by itself: its columns, and a reading's values in them, or null when it has none. */
    class Part(val columns: String, val values: (SensorReading) -> String?)

    /** [part] as CSV lines after the header: short, since Muse reads all of it. */
    fun lines(part: Part, zone: ZoneId): List<String> = kept.mapNotNull { r ->
        part.values(r)?.let { "${TIME.format(Instant.ofEpochMilli(r.at).atZone(zone))},$it" }
    }

    companion object {
        const val KEEP_MS = 24 * 60 * 60_000L
        val LIGHT = Part("time,light_lux,screen_percent") { "${it.lux ?: ""},${it.screen ?: ""}" }
        /** Nothing for the time when no phone was set. */
        val NEARBY = Part("time,owner,signal_dbm") { r -> r.owner.ifEmpty { null }?.let { "$it,${r.dbm ?: ""}" } }
        private val TIME = DateTimeFormatter.ofPattern("MM-dd HH:mm")
    }
}
