package io.github.muserooms.room

import java.io.File
import java.io.IOException

/** Muse's VM with [files] on it; without them, the link is down. */
internal class FakeVm(var files: Map<String, ByteArray>? = null) {
    /** Runs while a file is on its way. */
    var meanwhile = {}
    fun has(path: String, content: String) = has(path, content.toByteArray())
    fun has(path: String, content: ByteArray) { files = files.orEmpty() + (path to content) }

    val reads = VmFiles.Vm { path, max, _, out ->
        val file = files?.let { it[path] ?: error("no $path") } ?: throw IOException("not connected")
        check(file.size <= max)
        out.write(file)
        meanwhile()
        file.size.toLong()
    }
}

/** Reads every picture and video as what a test says. */
internal class FakeMedia(var size: Pair<Int, Int>? = 1440 to 480, var frames: List<IntArray> = listOf(grey(10), grey(200)), var plays: Boolean = true) : SceneMedia {
    override fun picture(file: File) = size ?: throw io.github.muserooms.muse.protocol.CommandFailure("not_image", "Could not decode the picture")
    override fun clip(file: File) = Clip(size?.first, size?.second, frames, plays)
    override fun lengthMs(file: File) = 2_540L

    companion object {
        fun grey(level: Int) = IntArray(16) { level * 0x010101 }
    }
}
