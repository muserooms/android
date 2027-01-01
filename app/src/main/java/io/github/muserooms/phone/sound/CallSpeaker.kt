package io.github.muserooms.phone.sound

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.audio.VoiceLift
import java.io.Closeable
import kotlin.math.roundToInt

/** Where the caller is heard. */
internal interface CallSpeaker : Closeable {
    /** Never waits: sound that finds no room is lost rather than played late. */
    fun play(samples: ShortArray)
    /** For the log. */
    val report: String get() = ""
}

/**
 * The Echo Show's speaker, on the voice call volume and as loud as Muse's voice: the music volume is muted
 * while the owner is on the phone.
 */
internal class EchoSpeaker(private val volume: CallVolume) : CallSpeaker {
    private val converter = PhoneToSpeaker()
    /** Less than for Muse: what comes out of the speaker can go back to the caller. */
    private val lift = VoiceLift(startDb = 6f, mostDb = 10f, rate = CallSound.RATE)
    private val track: AudioTrack
    private val room: PlayRoom

    init {
        val least = AudioTrack.getMinBufferSize(CallSound.SPEAKER_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(CallSound.SPEAKER_RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .setBufferSizeInBytes(least)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        room = PlayRoom(STEP, track.bufferCapacityInFrames)
        track.bufferSizeInFrames = room.frames
        try { track.play() } catch (e: Exception) { track.release(); throw e }
    }

    override fun play(samples: ShortArray) {
        val sound = converter.convert(lift.feed(samples, volume.voiceTrimDb))
        if (room.follow(track.underrunCount)) {
            track.bufferSizeInFrames = room.frames
            track.write(ShortArray(STEP), 0, STEP, AudioTrack.WRITE_NON_BLOCKING)
        }
        track.write(sound, 0, sound.size, AudioTrack.WRITE_NON_BLOCKING)
    }

    override val report get() = "speaker: ${room.frames * 1_000 / CallSound.SPEAKER_RATE} ms may wait, ${track.underrunCount} breaks, caller ${lift.speechDb?.roundToInt()} dB, up by ${lift.liftDb.roundToInt()} dB, trim ${volume.voiceTrimDb.roundToInt()} dB"

    override fun close() {
        runCatching { track.pause(); track.flush() }
        track.release()
    }

    private companion object {
        /** The Echo Show's audio takes 16 ms at a time. */
        const val STEP = CallSound.SPEAKER_RATE * 16 / 1_000
    }
}
