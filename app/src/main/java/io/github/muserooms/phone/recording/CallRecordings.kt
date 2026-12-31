package io.github.muserooms.phone.recording

import io.github.muserooms.base.becomes
import io.github.muserooms.muse.protocol.SecretSealer
import java.io.File

/**
 * The recorded calls, on this device only, for a day and never more than the last few. A call is a file for each part,
 * named after when it began, the part and its seconds: 1735440000000-0-93.sealed. The files are encrypted: the
 * device's storage is not. What a call has so far is a draft, 1735440000000-0-30.draft, until its part is whole.
 */
internal class CallRecordings(
    private val dir: File,
    private val sealer: SecretSealer,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    data class Recording(val startedAt: Long, val seconds: Int, val parts: List<File>)

    /** When the call that is being recorded now began; null when none is. */
    private var recording: Long? = null

    private class Part(val file: File, val startedAt: Long, val number: Int, val seconds: Int)

    /** Newest first. */
    @Synchronized
    fun list(): List<Recording> {
        prune()
        return parts().groupBy { it.startedAt }.map { (at, parts) ->
            Recording(at, parts.sumOf { it.seconds }, parts.sortedBy { it.number }.map { it.file })
        }.sortedByDescending { it.startedAt }
    }

    /** A call that began at [startedAt] is being recorded, until [ended]. */
    @Synchronized
    fun began(startedAt: Long) { recording = startedAt }

    @Synchronized
    fun ended(startedAt: Long) { if (recording == startedAt) recording = null }

    @Synchronized
    fun save(startedAt: Long, part: Int, seconds: Int, ogg: ByteArray) {
        if (part > 0 || seconds >= SHORTEST_S) write("$startedAt-$part-$seconds.sealed", ogg)
        drafts().filter { it.startedAt == startedAt && it.number == part }.forEach { it.file.delete() }
        prune()
    }

    /** The part so far, in place of what was kept of it: if the app is killed in the call, this much is there. */
    @Synchronized
    fun draft(startedAt: Long, part: Int, seconds: Int, ogg: ByteArray) {
        val before = drafts().filter { it.startedAt == startedAt && it.number == part }
        val now = write("$startedAt-$part-$seconds.draft", ogg)
        before.filter { it.file != now }.forEach { it.file.delete() }
    }

    /** Whole or not at all: the app can be killed while it writes. */
    private fun write(name: String, ogg: ByteArray): File {
        dir.mkdirs()
        val file = File(dir, name)
        val half = File(dir, "$name.tmp")
        half.writeBytes(sealer.seal(ogg))
        if (!half.becomes(file)) { half.delete(); throw java.io.IOException("could not keep the recording") }
        return file
    }

    /** Drafts of a call that is over: the app was killed in it. They are its last part. */
    private fun takeUpDrafts() {
        dir.listFiles { f -> f.name.endsWith(".tmp") }?.forEach { it.delete() }
        val whole = parts().map { it.startedAt to it.number }.toSet()
        drafts().filter { it.startedAt != recording }.groupBy { it.startedAt to it.number }.forEach { (part, drafts) ->
            val longest = drafts.maxBy { it.seconds }
            if (part !in whole) longest.file.renameTo(File(dir, longest.file.name.replace(".draft", ".sealed")))
            drafts.forEach { it.file.delete() }
        }
    }

    /** One of [Recording.parts] as it was recorded. */
    fun read(part: File): ByteArray = sealer.open(part.readBytes())

    /** Deletes one call; true when it was there. */
    @Synchronized
    fun delete(startedAt: Long): Boolean = parts().filter { it.startedAt == startedAt }.map { it.file.delete() }.any { it }

    @Synchronized
    fun clear() {
        val now = recording
        dir.listFiles()?.filter { now == null || !it.name.startsWith("$now-") }?.forEach { it.delete() }
    }

    /** Deletes what is too old or too many. */
    @Synchronized
    fun prune() {
        takeUpDrafts()
        val all = parts()
        val keep = all.map { it.startedAt }.distinct().filter { clock() - it < KEEP_MS }.sortedDescending().take(MOST).toSet()
        all.filter { it.startedAt !in keep }.forEach { it.file.delete() }
    }

    private fun parts() = named("sealed")
    private fun drafts() = named("draft")

    private fun named(kind: String) = dir.listFiles().orEmpty().mapNotNull { f ->
        NAME.matchEntire(f.name)?.destructured?.let { (at, part, seconds, end) ->
            Part(f, at.toLong(), part.toInt(), seconds.toInt()).takeIf { end == kind }
        }
    }

    companion object {
        const val MOST = 5
        const val KEEP_MS = 24 * 60 * 60_000L
        /** Nobody said anything worth keeping. */
        const val SHORTEST_S = 3
        private val NAME = Regex("""(\d+)-(\d+)-(\d+)\.(sealed|draft)""")
    }
}
