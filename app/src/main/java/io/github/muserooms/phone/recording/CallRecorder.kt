package io.github.muserooms.phone.recording

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.system.Os
import android.system.OsConstants
import io.github.muserooms.phone.sound.CallSound
import io.github.muserooms.phone.sound.CallTape
import io.github.muserooms.phone.sound.TapeMix
import java.io.FileDescriptor
import java.io.FileInputStream
import java.nio.ByteOrder
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Writes a call into [recordings] as Ogg Opus, in parts small enough to send. A part is made in memory, so nothing
 * unencrypted reaches the storage. What there is of it is kept every [DRAFT_SAMPLES], encrypted too, in case the app
 * is killed. Works on a thread of its own.
 */
internal class CallRecorder(
    private val recordings: CallRecordings,
    private val log: (String) -> Unit,
    private val newPart: () -> Part = ::OggPart,
    /** It stopped by itself. */
    private val onLost: () -> Unit,
) : CallTape {
    /** One part of a call, on its way to a file. */
    interface Part : AutoCloseable {
        fun write(samples: ShortArray)
        /** The file as it is now; more can be written then. */
        fun soFar(): ByteArray
        /** The whole file; nothing can be written then. */
        fun finish(): ByteArray
    }

    private val mix = TapeMix()
    private val blocks = LinkedBlockingQueue<ShortArray>(MAX_WAITING)
    @Volatile private var closed = false
    @Volatile override var broken = false
        private set

    init {
        thread(name = "call-tape") {
            val started = System.currentTimeMillis()
            recordings.began(started)
            try { write(started) } catch (e: Exception) {
                log("the call is not recorded: ${e.message}")
                broken = true
            } finally {
                recordings.ended(started)
            }
            if (!closed) { broken = true; onLost() }
        }
    }

    override fun caller(samples: ShortArray) { if (!closed) mix.caller(samples) }
    override fun room(samples: ShortArray) { if (!closed) blocks.offer(mix.room(samples)) }
    override fun close() { closed = true }

    private fun write(started: Long) {
        var part = 0
        while (part < MOST_PARTS && !(closed && blocks.isEmpty())) {
            newPart().use { out ->
                val samples = fill(out) { soFar -> keepDraft(started, part, soFar, out) }
                // The call can end right where a part did: there is nothing in the next one then.
                if (samples > 0) recordings.save(started, part, (samples / CallSound.RATE).toInt(), out.finish())
            }
            part++
        }
        log("the call is recorded, $part parts")
    }

    /** A recording goes on without its draft. */
    private fun keepDraft(started: Long, part: Int, samples: Long, out: Part) {
        try { recordings.draft(started, part, (samples / CallSound.RATE).toInt(), out.soFar()) }
        catch (e: Exception) { log("no draft of the recording: ${e.message}") }
    }

    /** Fills one part; returns how many samples it has. */
    private fun fill(out: Part, onDraft: (Long) -> Unit): Long {
        var samples = 0L
        var nextDraft = DRAFT_SAMPLES
        while (samples < PART_SAMPLES) {
            val block = blocks.poll(200, TimeUnit.MILLISECONDS) ?: if (closed) break else continue
            out.write(block)
            samples += block.size
            if (samples >= nextDraft && samples < PART_SAMPLES) {
                nextDraft += DRAFT_SAMPLES
                onDraft(samples)
            }
        }
        return samples
    }

    private companion object {
        /** Six seconds. */
        const val MAX_WAITING = 300
        /** Eight minutes: with room to spare under the 2 MiB a message may carry. */
        const val PART_SAMPLES = CallSound.RATE * 60L * 8
        /** Half a minute: what a killed app may lose. */
        const val DRAFT_SAMPLES = CallSound.RATE * 30L
        /** 64 minutes. */
        const val MOST_PARTS = 8
    }
}

/** [CallRecorder.Part] as Ogg Opus in memory. */
private class OggPart : CallRecorder.Part {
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
            setInteger(MediaFormat.KEY_PCM_ENCODING, android.media.AudioFormat.ENCODING_PCM_16BIT)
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
