package io.github.muserooms.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.Executors

/** The short sounds around a conversation: the clips of res/raw, or [Chimes] without them. */
internal class EarconPlayer(
    /** The volume of a chime's player, from 0 to 1. */
    private val volume: () -> Float,
) {
    private companion object {
        /** Playback volume of the res/raw earcon clips (0.0 to 1.0); the clips are mastered loud. */
        const val CLIP_VOLUME = 0.4f
    }

    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "muserooms-earcon").apply { isDaemon = true }
    }

    @Volatile private var connectClip: Clip? = null
    @Volatile private var disconnectClip: Clip? = null

    /**
     * Loads the earcons from res/raw (earcon_connect.wav, earcon_disconnect.wav) when present.
     * Without them the synthesized chimes are used.
     */
    fun loadClips(context: Context) {
        if (connectClip != null) return
        connectClip = loadWav(context, "earcon_connect")
        disconnectClip = loadWav(context, "earcon_disconnect")
    }

    private fun loadWav(context: Context, name: String): Clip? = try {
        val id = context.resources.getIdentifier(name, "raw", context.packageName)
        if (id == 0) null else context.resources.openRawResource(id).use { Clip.ofWav(it.readBytes()) }
    } catch (_: Exception) {
        null
    }

    fun playWakeChime() = play(connectClip) { Chimes.wake }

    /** Silent when the connect earcon is used: it already played at the wake word. */
    fun playReadyChime() {
        if (connectClip == null) play(Chimes.ready)
    }

    /** One short note: something was taken, go on. */
    fun playStepChime() = play(Chimes.ready, share = 0.6f)

    fun playEndChime() = play(disconnectClip) { Chimes.end }

    /** Length of the wake earcon, for muting the microphone while it plays. */
    fun wakeChimeDurationMs(): Long = (connectClip ?: Chimes.wake).ms

    /** [chime] is made only when it is needed: making it takes time, and the wake word waits for its sound. */
    private inline fun play(clip: Clip?, chime: () -> Clip) = if (clip != null) play(clip, CLIP_VOLUME) else play(chime())

    private fun play(clip: Clip, share: Float = 1f) {
        executor.execute {
            var track: AudioTrack? = null
            try {
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            // With Muse's voice, on its own stream: the call may turn the music down.
                            .setUsage(VoiceOutput.usage)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(clip.sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(clip.pcm.size)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
                track.write(clip.pcm, 0, clip.pcm.size)
                track.setVolume(share * volume())
                track.play()
                Thread.sleep(clip.ms + 90L)
            } catch (_: Exception) {
            } finally {
                try {
                    track?.stop()
                } catch (_: Exception) {
                }
                try {
                    track?.release()
                } catch (_: Exception) {
                }
            }
        }
    }
}
