package io.github.muserooms.files

import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.muse.protocol.NoiseHeader
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Files that Muse made on its VM, for any feature that takes one. [VmDownload] reads them; here is the link, and where they land. */
internal object VmFiles {
    private val one = Mutex()

    /** Muse often sends a few files at once, such as two widgets. A long video is not waited for to its end. */
    private const val TURN_MS = 20_000L

    /** [work] with no other large file on its way: two at once could fill the storage unnoticed. Waits [turnMs] for its turn. */
    suspend fun <T> alone(turnMs: Long = TURN_MS, work: suspend () -> T): T {
        var mine = false
        try {
            withTimeoutOrNull(turnMs) { one.lock(); mine = true }
            if (!mine) throw CommandFailure("busy", "Another file is still being downloaded. Try again in a minute.")
            return work()
        } finally { if (mine) one.unlock() }
    }

    /** Where the files are: Muse's VM, over one session with it. */
    fun interface Vm {
        /** Writes the file at [path] to [out], [max] bytes at the most, while [d] has the space; its size. */
        suspend fun read(path: String, max: Int, d: File, out: OutputStream): Long
    }

    fun on(session: LinkSession) = Vm { path, max, d, out ->
        VmDownload.receive(max, d::getUsableSpace, out) { range, buffer, consume ->
            session.streamHttp(method = "GET", path = "/fs/raw/" + VmDownload.encode(path), headers = listOf(NoiseHeader("Range", range)),
                maxBufferBytes = buffer) { status, stream ->
                consume(VmDownload.Reply(status, stream.responseHeaders.firstOrNull { it.key.equals("Content-Range", true) }?.value, stream::readChunk))
            }
        }
    }

    /** A path as Muse gives it, within its VM's own folder. */
    fun checkPath(raw: String): String {
        val path = raw.trim().trimStart('/')
        if (path.isEmpty() || path.split('/').any { it == ".." }) {
            throw CommandFailure("bad_params", "Give a file path on this VM, e.g. workspace/room.mp4")
        }
        return path
    }

    /** Temp files older than this are leftovers of a save that died on the way. */
    private const val STALE_INCOMING_MS = 60 * 60_000L

    /** A downloaded file, still under its hidden temp name in the folder it was fetched for. */
    class Incoming(val file: File, val size: Long)

    /** Downloads a file from the VM for another feature, one download at a time. */
    suspend fun fetch(vm: Vm, path: String, max: Int, d: File, ext: String): Incoming =
        alone { receive(vm, path, max, d, ext) }

    /**
     * Streams a file from the VM straight into a fresh hidden temp file in [d] (listings skip
     * hidden files), so a large video never sits in memory. Clears leftovers from a failed
     * earlier save (an hour old) first, and checks for room once the size is known. Call it within
     * [alone]; on any failure the temp file is gone.
     */
    suspend fun receive(vm: Vm, path: String, max: Int, d: File, ext: String): Incoming =
        withContext(Dispatchers.IO) {
            // Only stale leftovers: another feature may still be unpacking or renaming its fresh one.
            val staleBefore = System.currentTimeMillis() - STALE_INCOMING_MS
            d.listFiles()?.filter { it.name.startsWith(".incoming") && it.lastModified() < staleBefore }
                ?.forEach { it.deleteRecursively() }
            val tmp = File(d, ".incoming-${System.nanoTime()}.$ext")
            try {
                Incoming(tmp, tmp.outputStream().buffered().use { out -> vm.read(path, max, d, out) })
            } catch (e: Throwable) {
                tmp.delete()
                throw e
            }
        }

    /** A small file from the VM, whole, such as an MP3 for `sound.speak`. [d] is where the space is checked. */
    suspend fun fetch(vm: Vm, path: String, max: Int, d: File): ByteArray = withContext(Dispatchers.IO) {
        ByteArrayOutputStream().also { vm.read(path, max, d, it) }.toByteArray()
    }
}
