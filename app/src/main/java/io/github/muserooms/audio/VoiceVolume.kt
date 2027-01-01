package io.github.muserooms.audio

import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler

/**
 * The volume of the voice call stream, where Muse's voice, the chimes and a caller play: a step of the stream, and what
 * the sound itself is trimmed by between two steps ([VoiceSteps]).
 */
internal class VoiceVolume(
    /** Whether Android's call volume is left as the owner set it. */
    private val keepsCallVolume: () -> Boolean,
    private val main: () -> Handler,
) {
    /** What a voice is turned up (or down) by, for the step the stream is at. */
    @Volatile var trimDb = 0f
        private set

    /** The caller's level in a phone call, on the music's scale; null outside one. */
    @Volatile var callLevel: Int? = null

    /**
     * Made once, at the app's start. While something plays on the voice stream Android's answer for the music follows
     * the voice's volume.
     */
    @Volatile private var steps: VoiceSteps? = null
    private var raise: Runnable? = null

    /** Android's call volume as last seen outside a phone call, where it is kept. */
    private var kept: Int? = null
    /** A phone call has changed it. */
    private var borrowed = false

    fun steps(audio: AudioManager): VoiceSteps = steps ?: run {
        fun db(stream: Int, index: Int): Float? = runCatching {
            audio.getStreamVolumeDb(stream, index, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER)
        }.getOrNull()?.takeUnless { it.isNaN() }
        val least = audio.getStreamMinVolume(STREAM)
        VoiceSteps((0..audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).map { db(AudioManager.STREAM_MUSIC, it) },
            (least..audio.getStreamMaxVolume(STREAM)).map { db(STREAM, it) }, least).also { steps = it }
    }

    /** The caller is not at [callLevel]: the phone set Android's call volume, or a raise is still to come. */
    fun callerMoved(audio: AudioManager): Boolean {
        val level = callLevel ?: return false
        return audio.getStreamVolume(STREAM) != steps(audio).of(level).index
    }

    /** Muse's voice to go with the music's own level [music], or the caller's to its own. */
    fun follow(audio: AudioManager, music: Int) {
        raise?.let(main()::removeCallbacks)
        raise = null
        val caller = callLevel
        val step = steps(audio).of(caller ?: music)
        if (keepsCallVolume()) {
            if (caller == null) {
                val before = kept
                if (borrowed && before != null) runCatching { audio.setStreamVolume(STREAM, before, 0) }
                else kept = audio.getStreamVolume(STREAM)
                borrowed = false
                // Only ever down: the owner chose how loud it may be.
                trimDb = step.trimDb.coerceAtMost(0f)
                return
            }
            borrowed = true
        }
        fun set() { runCatching { audio.setStreamVolume(STREAM, step.index, 0) } }
        val now = audio.getStreamVolume(STREAM)
        trimDb = step.trimDb
        // Up only once what was already trimmed for the lower step has played: it would come out far too loud.
        if (step.index > now) raise = Runnable { set() }.also { main().postDelayed(it, PLAYED_MS) }
        else if (step.index != now) set()
    }

    private companion object {
        const val STREAM = AudioManager.STREAM_VOICE_CALL
        /** Longer than the voice waiting in the player. */
        const val PLAYED_MS = 300L
    }
}
