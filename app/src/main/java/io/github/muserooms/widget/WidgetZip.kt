package io.github.muserooms.widget

import io.github.muserooms.muse.protocol.CommandFailure
import java.io.File
import java.util.zip.ZipException
import java.util.zip.ZipInputStream

/** A widget sent as a zip. */
internal object WidgetZip {
    private const val MAX_UNZIPPED = 12L * 1024 * 1024
    private const val MAX_ENTRIES = 100

    /**
     * Unpacks a widget zip into a fresh hidden folder in [d]. Refuses paths that climb out, too
     * many files or too many bytes, and a zip without index.html; a zip of one folder is
     * unpacked from inside that folder.
     */
    fun unpack(zip: File, d: File): File {
        val out = File(d, ".incoming-dir-${System.nanoTime()}")
        val root = out.canonicalFile
        try {
            var count = 0
            var total = 0L
            ZipInputStream(zip.inputStream().buffered()).use { zin ->
                while (true) {
                    val e = zin.nextEntry ?: break
                    if (++count > MAX_ENTRIES) throw CommandFailure("too_many_files", "Up to $MAX_ENTRIES files in a widget zip")
                    val target = File(root, e.name).canonicalFile
                    if (!target.path.startsWith(root.path + File.separator)) throw CommandFailure("invalid_zip", "A path in the zip leaves its folder")
                    if (e.isDirectory) { target.mkdirs(); continue }
                    target.parentFile?.mkdirs()
                    target.outputStream().use { o ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val n = zin.read(buf)
                            if (n < 0) break
                            total += n
                            if (total > MAX_UNZIPPED) throw CommandFailure("too_large", "The widget unpacks to more than ${MAX_UNZIPPED / (1024 * 1024)} MiB")
                            o.write(buf, 0, n)
                        }
                    }
                }
            }
            if (!File(root, "index.html").isFile) {
                val only = root.listFiles()?.singleOrNull()?.takeIf { it.isDirectory && File(it, "index.html").isFile }
                    ?: throw CommandFailure("no_index", "The zip needs an index.html at its top")
                val lifted = File(d, ".incoming-dir-${System.nanoTime()}")
                if (!only.renameTo(lifted)) throw CommandFailure("failed", "Could not unpack the widget")
                root.deleteRecursively()
                return lifted
            }
            return root
        } catch (e: CommandFailure) {
            out.deleteRecursively(); throw e
        } catch (e: ZipException) {
            out.deleteRecursively(); throw CommandFailure("invalid_zip", "Could not read the zip")
        } catch (e: Exception) {
            out.deleteRecursively(); throw CommandFailure("failed", "Could not unpack the widget")
        }
    }
}
