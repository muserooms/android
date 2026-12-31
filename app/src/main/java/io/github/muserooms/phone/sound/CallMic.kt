package io.github.muserooms.phone.sound

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import io.github.muserooms.audio.MicLoan
import java.io.Closeable
import java.io.IOException

/** What the caller hears of the room. */
internal interface CallMic : Closeable {
    /** The next short block at [CallSound.RATE], or null when the microphone has stopped. */
    fun read(): ShortArray?
}

/**
 * The Echo Show's microphone as Amazon prepares it for calls: even loudness, less noise, and without the
 * speaker's own sound. It is silent while "Hey Muse" listens, so that one is closed during the call.
 */
internal class EchoMic(private val loan: MicLoan) : CallMic {
    private val record: AudioRecord

    init {
        val least = AudioRecord.getMinBufferSize(CallSound.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        loan.take()
        @SuppressLint("MissingPermission")
        record = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, CallSound.RATE, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(least, BLOCK * 2 * 8))
        try {
            if (record.state != AudioRecord.STATE_INITIALIZED) throw IOException("the microphone did not open")
            record.startRecording()
        } catch (e: Exception) {
            close()
            throw e
        }
    }

    override fun read(): ShortArray? {
        val block = ShortArray(BLOCK)
        val count = record.read(block, 0, BLOCK, AudioRecord.READ_BLOCKING)
        return if (count <= 0) null else if (count == BLOCK) block else block.copyOf(count)
    }

    override fun close() {
        runCatching { record.stop() }
        record.release()
        loan.giveBack()
    }

    private companion object {
        /** 20 ms, as the device's audio brings it. */
        const val BLOCK = CallSound.RATE / 50
    }
}
