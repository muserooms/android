package io.github.muserooms.phone.recording

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaFormat
import android.media.MediaMuxer
import android.system.Os
import android.system.OsConstants
import io.github.muserooms.phone.sound.CallSound
import java.io.FileDescriptor
import java.io.FileInputStream
import java.nio.ByteOrder

/** [CallRecorder.Part] as Ogg Opus in memory. */
internal class OggPart : CallRecorder.Part {
    private val memory: FileDescriptor = Os.memfd_create("call", 0)
    private var encoder: OggOpus? = try { OggOpus(memory) } catch (e: Exception) { Os.close(memory); throw e }

    override fun write(samples: ShortArray) { encoder!!.write(samples) }

    /** Without moving the place where the file is written on. */
    override fun soFar(): ByteArray {
        val bytes = ByteArray(Os.fstat(memory).st_size.toInt())
        var at = 0
        while (at < bytes.size) {
            val got = Os.pread(memory, bytes, at, bytes.size - at, at.toLong())
            if (got <= 0) break
            at += got
        }
        return bytes.copyOf(at)
    }

    override fun finish(): ByteArray {
        endFile()
        Os.lseek(memory, 0, OsConstants.SEEK_SET)
        return FileInputStream(memory).readBytes()
    }

    override fun close() { try { endFile() } finally { Os.close(memory) } }

    private fun endFile() { encoder.also { encoder = null }?.close() }
}

/** Android's own Opus encoder into an Ogg file. */
private class OggOpus(file: FileDescriptor) : AutoCloseable {
    private val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_OPUS)
    private val muxer = MediaMuxer(file, MediaMuxer.OutputFormat.MUXER_OUTPUT_OGG)
    private val info = MediaCodec.BufferInfo()
    private var track = -1
    private var written = 0L

    init {
        codec.configure(MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_OPUS, CallSound.RATE, 1).apply {
            setInteger(MediaFormat.KEY_BIT_RATE, BIT_RATE)
            setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
        }, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
    }

    fun write(samples: ShortArray) {
        var from = 0
        while (from < samples.size) {
            val index = codec.dequeueInputBuffer(WAIT_US)
            if (index >= 0) {
                val shorts = codec.getInputBuffer(index)!!.order(ByteOrder.nativeOrder()).asShortBuffer()
                val count = minOf(shorts.remaining(), samples.size - from)
                shorts.put(samples, from, count)
                codec.queueInputBuffer(index, 0, count * 2, micros(), 0)
                from += count
                written += count
            }
            drain(0)
        }
    }

    private fun micros() = written * 1_000_000 / CallSound.RATE

    /** True once the encoder has given all it had. */
    private fun drain(waitUs: Long): Boolean {
        while (true) {
            val index = codec.dequeueOutputBuffer(info, waitUs)
            if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                track = muxer.addTrack(codec.outputFormat)
                muxer.start()
            } else if (index >= 0) {
                val data = codec.getOutputBuffer(index)!!
                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0 && track >= 0) muxer.writeSampleData(track, data, info)
                codec.releaseOutputBuffer(index, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return true
            } else return false
        }
    }

    override fun close() {
        try {
            val index = codec.dequeueInputBuffer(END_WAIT_US)
            if (index >= 0) codec.queueInputBuffer(index, 0, 0, micros(), MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            var looks = 0
            while (index >= 0 && !drain(WAIT_US) && looks++ < 100) Unit
        } finally {
            runCatching { codec.stop() }
            codec.release()
            runCatching { if (track >= 0) muxer.stop() }
            muxer.release()
        }
    }

    private companion object {
        /** Clear enough for speech at 16 kHz. */
        const val BIT_RATE = 16_000
        const val WAIT_US = 10_000L
        const val END_WAIT_US = 500_000L
    }
}
