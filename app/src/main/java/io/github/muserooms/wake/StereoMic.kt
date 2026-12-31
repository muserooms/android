package io.github.muserooms.wake

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import io.github.muserooms.device.StereoMicTuning
import io.github.muserooms.muse.rtc.Pcm48To24
import java.io.IOException
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The microphone opened at 48 kHz in stereo and unprocessed, for a model whose usual sound is garbled. Throws when it cannot be. */
@SuppressLint("MissingPermission")
internal class StereoMic(tuning: StereoMicTuning) : OpenMic {
    private val samples = ShortArray(OneChannel.FRAME * 2)
    private val channel = OneChannel(tuning)
    private val record = AudioRecord(
        MediaRecorder.AudioSource.UNPROCESSED, RATE, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT,
        maxOf(samples.size * 2 * FRAMES_KEPT, AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_STEREO, AudioFormat.ENCODING_PCM_16BIT)),
    )

    init {
        try {
            check(record.state == AudioRecord.STATE_INITIALIZED) { "not initialized" }
            record.startRecording()
            check(record.recordingState == AudioRecord.RECORDSTATE_RECORDING) { "not recording" }
        } catch (e: RuntimeException) {
            record.release()
            throw e
        }
    }

    override suspend fun nextFrame(): ByteArray = withContext(Dispatchers.IO) {
        var read = 0
        while (read < samples.size) {
            val count = record.read(samples, read, samples.size - read, AudioRecord.READ_BLOCKING)
            if (count <= 0) throw IOException("AudioRecord read failed ($count)")
            read += count
        }
        channel.feed(samples)
    }

    override fun close() = record.release()

    private companion object {
        const val RATE = 48_000
        const val FRAMES_KEPT = 4
    }
}

/**
 * One channel of 48 kHz stereo as 24 kHz mono: without its rumble, and louder, as unprocessed sound is quiet. The gain goes
 * down at once before a loud frame would be cut off, and comes back slowly, so that the room's noise does not pump. Pure.
 */
internal class OneChannel(private val tuning: StereoMicTuning) {
    private val down = Pcm48To24()
    private val mono = DoubleArray(FRAME)
    private var last = 0.0
    private var high = 0.0
    private var gain = tuning.mostGain

    /** [input] is one frame, left and right in turn. */
    fun feed(input: ShortArray): ByteArray {
        require(input.size == FRAME * 2) { "not a whole frame" }
        val first = if (tuning.right) 1 else 0
        var peak = 1.0
        for (i in mono.indices) {
            val v = input[i * 2 + first].toDouble()
            high = RUMBLE * (high + v - last)
            last = v
            mono[i] = high
            peak = maxOf(peak, abs(high))
        }
        gain = minOf(tuning.mostGain, CEILING / peak, gain * RISE)
        val pcm = ByteArray(FRAME * 2)
        for (i in mono.indices) {
            val v = (mono[i] * gain).roundToInt()
            pcm[2 * i] = v.toByte()
            pcm[2 * i + 1] = (v shr 8).toByte()
        }
        return down.feed(pcm)
    }

    companion object {
        /** Samples of one channel in 40 ms at 48 kHz. */
        const val FRAME = 1920
        /** A high-pass from about 76 Hz. */
        private const val RUMBLE = 0.990
        private const val CEILING = 28_000.0
        /** For each frame. */
        private const val RISE = 1.035
    }
}
