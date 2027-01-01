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
        var written = 0L
        var total = -1L
        while (total < 0 || written < total) {
            val start = written
            val end = start + CHUNK - 1
            val more = source.ask("bytes=$start-$end", CHUNK * 2) { reply ->
                val status = reply.status
                when {
                    status == 404 -> throw CommandFailure("not_found", "Check the file path on this VM")
                    status == 416 && total == written -> return@ask false
                    status != 200 && status != 206 -> throw CommandFailure("download_failed", "Download failed with HTTP $status")
                }
                if (status == 206) {
                    val m = reply.range?.let { CONTENT_RANGE.matchEntire(it.trim()) }
                        ?: throw CommandFailure("download_failed", "The VM sent an unexpected range")
                    if (m.groupValues[1].toLong() != start) throw CommandFailure("changed", "The file changed while downloading")
                    val size = m.groupValues[3].toLong()
                    // A different size mid-way means the VM rewrote the file; never mix old and new bytes.
                    if (total >= 0 && size != total) throw CommandFailure("changed", "The file changed while downloading")
                    if (total < 0 && free() < size + FREE_MARGIN) throw CommandFailure("no_space", "The device is low on storage")
                    total = size
                } else if (start != 0L) {
                    throw CommandFailure("download_failed", "The VM does not support partial downloads")
                }
                if (total > max) throw CommandFailure("too_large", "The file is larger than ${max / (1024 * 1024)} MiB")
                var got = 0
                while (true) {
                    val chunk = reply.next() ?: break
                    got += chunk.size
                    if (written + chunk.size > max) throw CommandFailure("too_large", "The file is too large")
                    // A full reply gives no size up front, so watch the room as it arrives.
                    if (status == 200 && free() < chunk.size + FREE_MARGIN) throw CommandFailure("no_space", "The device is low on storage")
                    out.write(chunk)
                    written += chunk.size
                }
                if (status == 200) total = written
                got > 0
            }
            if (!more) break
        }
        if (written == 0L) throw CommandFailure("empty", "The file is empty")
        // An empty partial reply ends the loop early; a cut-off file must not be saved as complete.
        if (total >= 0 && written != total) throw CommandFailure("download_failed", "The download ended early; try again")
        return written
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
