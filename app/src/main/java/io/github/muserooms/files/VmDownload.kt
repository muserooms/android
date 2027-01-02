package io.github.muserooms.files

import io.github.muserooms.muse.protocol.CommandFailure
import java.io.OutputStream

/** Reads a file from Muse's VM in parts, and takes it only when it is whole and stayed the same all the while. Pure; [VmFiles] has the link. */
internal object VmDownload {
    private const val CHUNK = 64 * 1024
    private const val FREE_MARGIN = 32L * 1024 * 1024
    private val CONTENT_RANGE = Regex("bytes (\\d+)-(\\d+)/(\\d+)")

    /** The VM's answer to one part. [range]: its Content-Range; [next]: the bytes as they come, null at the end. */
    class Reply(val status: Int, val range: String?, val next: suspend () -> ByteArray?)

    /** Asks for the bytes in `range`, with room for `buffer` bytes on the way, and hands the answer to `consume`. */
    fun interface Source {
        suspend fun ask(range: String, buffer: Int, consume: suspend (Reply) -> Boolean): Boolean
    }

    /** Writes the file to [out] and returns its size. [free]: the room on the storage. */
    suspend fun receive(max: Int, free: () -> Long, out: OutputStream, source: Source): Long {
        val file = Incoming(max, free, out)
        while (file.wantsMore) {
            val start = file.written
            val more = source.ask("bytes=$start-${start + CHUNK - 1}", CHUNK * 2, file::take)
            if (!more) break
        }
        return file.whole()
    }

    /** The file as far as it has come. */
    private class Incoming(private val max: Int, private val free: () -> Long, private val out: OutputStream) {
        var written = 0L
            private set
        /** The file's size, or null before the VM has told it. */
        private var total: Long? = null

        val wantsMore: Boolean get() = total.let { it == null || written < it }

        /** Saves the part in [reply]; false when nothing more comes. */
        suspend fun take(reply: Reply): Boolean {
            when (reply.status) {
                200 -> if (written != 0L) throw CommandFailure("download_failed", "The VM does not support partial downloads")
                206 -> follow(reply.range)
                404 -> throw CommandFailure("not_found", "Check the file path on this VM")
                else -> throw CommandFailure("download_failed", "Download failed with HTTP ${reply.status}")
            }
            val before = written
            while (true) save(reply.next() ?: break, sizeKnown = reply.status == 206)
            if (reply.status == 200) total = written
            return written > before
        }

        /** The size of the file, once all of it is here. */
        fun whole(): Long {
            if (written == 0L) throw CommandFailure("empty", "The file is empty")
            // An empty partial reply ends the loop early; a cut-off file must not be saved as complete.
            if (written != total) throw CommandFailure("download_failed", "The download ended early; try again")
            return written
        }

        /** Checks that the part is the next one, of the same file as before, and that the file has room here. */
        private fun follow(range: String?) {
            val m = range?.let { CONTENT_RANGE.matchEntire(it.trim()) }
                ?: throw CommandFailure("download_failed", "The VM sent an unexpected range")
            if (m.groupValues[1].toLong() != written) throw CommandFailure("changed", "The file changed while downloading")
            val size = m.groupValues[3].toLong()
            // A different size mid-way means the VM rewrote the file; never mix old and new bytes.
            if (total != null && size != total) throw CommandFailure("changed", "The file changed while downloading")
            if (total == null && free() < size + FREE_MARGIN) throw CommandFailure("no_space", "The device is low on storage")
            if (size > max) throw CommandFailure("too_large", "The file is larger than ${max / (1024 * 1024)} MiB")
            total = size
        }

        private fun save(chunk: ByteArray, sizeKnown: Boolean) {
            if (written + chunk.size > max) throw CommandFailure("too_large", "The file is too large")
            // A full reply gives no size up front, so watch the room as it arrives.
            if (!sizeKnown && free() < chunk.size + FREE_MARGIN) throw CommandFailure("no_space", "The device is low on storage")
            out.write(chunk)
            written += chunk.size
        }
    }

    /** [path] as it goes into the address. */
    fun encode(path: String): String {
        val sb = StringBuilder()
        for (b in path.toByteArray(Charsets.UTF_8)) {
            val c = b.toInt() and 0xFF
            val ch = c.toChar()
            if (ch.isLetterOrDigit() && c < 0x80 || ch in "-._~/") sb.append(ch) else sb.append("%%%02X".format(c))
        }
        return sb.toString()
    }
}
