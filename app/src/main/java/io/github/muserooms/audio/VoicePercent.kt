package io.github.muserooms.audio

import io.github.muserooms.device.DeviceProfile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** How much of its loudness Muse's voice keeps on this model of device. */
internal object VoicePercent {
    val now get() = DeviceProfile.current.voice.percent

    /** [pcm], 16-bit sound, at [percent] of its height. The last step, so the voice's own levelling does not undo it. */
    fun of(pcm: ByteArray, percent: Int = now): ByteArray {
        if (percent == 100) return pcm
        val out = ByteArray(pcm.size)
        val from = ByteBuffer.wrap(pcm).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val to = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        while (from.hasRemaining()) to.put((from.get() * percent / 100).toShort())
        return out
    }
}
