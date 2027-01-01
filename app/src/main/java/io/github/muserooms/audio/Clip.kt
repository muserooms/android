package io.github.muserooms.audio

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** A short sound: 16-bit mono PCM and its sample rate. */
internal class Clip(val pcm: ByteArray, val sampleRate: Int) {
    val ms: Long get() = (pcm.size / 2L) * 1000L / sampleRate

    companion object {
        /** From a WAV file of 16-bit mono PCM; null for any other. Walks the chunks to find fmt and data. */
        fun ofWav(bytes: ByteArray): Clip? {
            val bb = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
            if (bytes.size < 12 || String(bytes, 0, 4) != "RIFF" || String(bytes, 8, 4) != "WAVE") return null
            var pos = 12
            var rate = 0
            var channels = 0
            var bits = 0
            while (pos + 8 <= bytes.size) {
                val id = String(bytes, pos, 4)
                val size = bb.getInt(pos + 4)
                val body = pos + 8
                if (id == "fmt ") {
                    channels = bb.getShort(body + 2).toInt()
                    rate = bb.getInt(body + 4)
                    bits = bb.getShort(body + 14).toInt()
                } else if (id == "data") {
                    if (channels != 1 || bits != 16 || rate <= 0) return null
                    val len = minOf(size, bytes.size - body)
                    return Clip(bytes.copyOfRange(body, body + len), rate)
                }
                pos = body + size + (size and 1)
            }
            return null
        }
    }
}
