package io.github.muserooms.audio

import android.content.Context
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import io.github.muserooms.base.OnceReady
import io.github.muserooms.device.DeviceProfile
import kotlin.math.pow

/**
 * The music turned down while Muse talks, with Muse's voice as loud as the volume setting.
 *
 * Asking Android to duck the music does nothing on Android 11 for the phone's Bluetooth music
 * (it plays through AAudio, which ignores the system's ducking, and the Bluetooth app is then
 * not told to duck itself). So the music stream itself goes down for the call. Muse's voice and
 * the chimes play on the voice call stream instead ([VoiceOutput]), kept at the music's level
 * ([VoiceVolume]), so they stay as loud. The voice is also turned up to a song's loudness ([LoudVoice]).
 */
internal class CallVolume(
    private val context: () -> Context?,
    /** Android's volumes. */
    private val audioOf: (Context) -> AudioManager? = { it.getSystemService(AudioManager::class.java) },
    /** Whether Android's call volume is left as the owner set it. */
    keepsCallVolume: () -> Boolean = { DeviceProfile.current.voice.keepsCallVolume },
) {
    companion object {
        private const val TAG = "MuseRoomsVolume"
        private const val MUSIC = AudioManager.STREAM_MUSIC
        /** The most of its level the music keeps while Muse talks. */
        const val DUCK_PERCENT = 35
        /** How far under Muse's voice the music goes, at least. Songs are made much louder than speech, so an even level drowns it. */
        const val UNDER_VOICE_DB = 18f
        /** A volume change the app made itself in this window is not shown on screen. */
        private const val SELF_CHANGE_MS = 600L

        /**
         * The music turned down for the call from [level]: [UNDER_VOICE_DB] under a voice at [voiceDb], and no more than
         * [DUCK_PERCENT] of its level, never to silence. The steps at the low end are large, so a share alone left the music
         * too near to the voice there. [musicDb] is the music's loudness at each level; without it the share alone counts.
         */
        fun duckedIndex(level: Int, voiceDb: Float? = null, musicDb: List<Float?> = emptyList()): Int {
            if (level <= 1) return level
            val share = maxOf(1, (level * DUCK_PERCENT + 50) / 100)
            if (voiceDb == null || musicDb.size <= share) return share
            return (share downTo 1).firstOrNull { i -> musicDb[i].let { it == null || it <= voiceDb - UNDER_VOICE_DB } } ?: 1
        }

        /**
         * After a restart during a call: the level to bring the music back to, or null. Only when the
         * music is still at the level the call set ([duckedTo]); someone else's change is kept.
         */
        fun recoveredIndex(current: Int, saved: Int, duckedTo: Int): Int? =
            if (saved >= 0 && current == duckedTo && saved != current) saved else null

        /**
         * The highest level of the music: a step is left above it for the voice ([VoiceSteps.ABOVE_MUSIC]), where the
         * voice has a stream of its own.
         */
        fun top(audio: AudioManager): Int =
            audio.getStreamMaxVolume(MUSIC).let { if (VoiceOutput.apart) maxOf(1, it - VoiceSteps.ABOVE_MUSIC) else it }
    }

    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val voice = VoiceVolume(keepsCallVolume, { main })
    private val onDisk = OnceReady(context, ::KeptMusicLevel)

    private fun service(): AudioManager? = context()?.let(audioOf)

    @Volatile private var selfChangeAt = 0L
    @Volatile private var duck: MusicDuck? = null
    /** The music's level before the call turned it down, while it is down; else null. */
    private val saved: Int? get() = duck?.saved

    val ducked: Boolean get() = saved != null

    @Synchronized
    private fun duck(audio: AudioManager): MusicDuck = duck ?: MusicDuck(object : MusicDuck.Music {
        override var level: Int
            get() = level(audio)
            set(index) {
                selfChangeAt = SystemClock.elapsedRealtime()
                setLevel(audio, index)
            }
        override val muted: Boolean get() = mutedForPhone
        override fun remember(level: Int?, to: Int) { onDisk.value?.ducked(level, to) }
    }).also { duck = it }

    /** Whether a volume change just now was the app's own (ducking, restoring, keeping the voice in step). */
    fun selfChange(now: Long = SystemClock.elapsedRealtime()): Boolean = now - selfChangeAt < SELF_CHANGE_MS

    /** The app started: music a call left turned down (the app stopped before it ended) comes back. */
    fun recover() {
        val kept = onDisk.value ?: return
        kept.takeFaded()?.let { service()?.setStreamVolume(MUSIC, it, 0) }
        val (level, to) = kept.takeDucked() ?: return
        if (saved != null) return
        val audio = service() ?: return
        // A call the app stopped in may have left the music muted, which reads as 0.
        val now = if (audio.isStreamMute(MUSIC)) lastAudible(audio) else null
        val back = recoveredIndex(now ?: audio.getStreamVolume(MUSIC), level, to) ?: return
        selfChangeAt = SystemClock.elapsedRealtime()
        audio.setStreamVolume(MUSIC, back, 0)
        Log.i(TAG, "music back to its volume after a restart")
    }

    /** Once, for a volume set before the voice was put above the music: the voice stays as it was, the music goes down. */
    fun makeRoom() {
        if (!VoiceOutput.apart || onDisk.value?.firstForRoom() != true) return
        val audio = service() ?: return
        val level = audio.getStreamVolume(MUSIC)
        if (level <= VoiceSteps.ABOVE_MUSIC) return
        selfChangeAt = SystemClock.elapsedRealtime()
        audio.setStreamVolume(MUSIC, level - VoiceSteps.ABOVE_MUSIC, 0)
    }

    /** The music is muted because the owner is on the phone ([PhoneQuiet]); its level then reads as 0. */
    @Volatile var mutedForPhone = false

    @Volatile private var fade: VolumeFade? = null

    /** The music stream's level, or the one it comes back to while it fades out. */
    private fun level(audio: AudioManager): Int = fade?.level ?: audio.getStreamVolume(MUSIC)

    private fun setLevel(audio: AudioManager, index: Int) {
        val f = fade
        if (f?.level != null) f.level = index else audio.setStreamVolume(MUSIC, index, 0)
    }

    /** Fades the music out, then runs [stop], which stops the player; [playing] tells when it did. */
    fun fadeOut(playing: () -> Boolean, stop: () -> Unit) {
        val audio = service() ?: return stop()
        main.post {
            val f = fade ?: VolumeFade({ audio.getStreamVolume(MUSIC) }, { index ->
                selfChangeAt = SystemClock.elapsedRealtime()
                audio.setStreamVolume(MUSIC, index, 0)
                // A restart in the middle must not leave the music silent.
                onDisk.value?.faded(fade?.level)
            }, { ms, step -> main.postDelayed(step, ms) }).also { fade = it }
            f.out(playing, stop)
        }
    }

    /** The music plays again: no fade may stop it or keep it down. */
    fun cancelFade() { main.post { fade?.cancel() } }

    /** Ends a fade at once, with the player stopped and the level back. On the main thread. */
    fun finishFade() { fade?.finish() }

    /** The music's own level: the one before the call while it is turned down, or muted for the phone. */
    fun musicIndex(audio: AudioManager): Int =
        saved ?: (if (mutedForPhone) lastAudible(audio) else null) ?: level(audio)

    /** Android keeps the level from before the mute, but not in the public SDK. */
    private fun lastAudible(audio: AudioManager): Int? = runCatching {
        audio.javaClass.getMethod("getLastAudibleStreamVolume", Int::class.javaPrimitiveType).invoke(audio, MUSIC) as Int
    }.getOrNull()

    /** Sets the music's own level; while the call has it down, the level it comes back to. */
    fun setMusicIndex(index: Int) {
        val audio = service() ?: return
        val i = index.coerceIn(0, top(audio))
        if (!duck(audio).change(i)) setLevel(audio, i)
        syncVoice()
    }

    /** What a voice is turned up (or down) by, for the step the voice stream is at ([VoiceSteps]). */
    val voiceTrimDb: Float get() = voice.trimDb

    /** The volume of a chime's player, for the same. */
    fun chimeVolume(): Float = playerVolume(voiceTrimDb)

    /** By how much the last conversation turned Muse's voice up: for the next one to start with, and for her recorded voice. */
    @Volatile var voiceLiftDb = VoiceLift.START_DB

    /** The volume of a player on the voice stream for Muse's recorded voice; it cannot go over 1. */
    fun clipVolume(): Float = (if (VoiceOutput.apart) playerVolume(voiceLiftDb + voiceTrimDb) else 1f) * VoicePercent.now / 100f

    /** The caller's level in a phone call, on the music's scale ([io.github.muserooms.phone.sound.CallLoudness]); null outside one. */
    var callLevel: Int? by voice::callLevel

    /** The caller is not at [callLevel]: the phone set Android's call volume, or a raise is still to come. */
    fun callerMoved(): Boolean =
        service()?.takeIf { VoiceOutput.apart }?.let(voice::callerMoved) ?: false

    /** Muse's voice to go with the music's own level, or the caller's to its own. */
    @Synchronized
    fun syncVoice() {
        if (!VoiceOutput.apart) return
        val audio = service() ?: return
        // Set higher by something else, such as Android's own settings.
        if (saved == null && fade?.level == null && audio.getStreamVolume(MUSIC) > top(audio)) audio.setStreamVolume(MUSIC, top(audio), 0)
        voice.follow(audio, musicIndex(audio))
    }

    /** The phone's music plays during a call (from its start, or started during it): the music goes down. */
    fun duck() {
        // Together with the music, Muse would go down too.
        if (saved != null || !VoiceOutput.apart) return
        val audio = service() ?: return
        syncVoice()
        val level = level(audio)
        val to = voice.steps(audio).run { duckedIndex(level, voiceLoudness(level), musicDb) }
        if (to == level) return
        duck(audio).down(level, to)
        Log.i(TAG, "music down for the call: $level to $to")
    }

    /** The call ended: the music back to its level, unless someone set another meanwhile. */
    fun restore() {
        if (duck?.back() != true) return
        syncVoice()
        Log.i(TAG, "music back to its volume")
    }

    /** The phone is free again and the music no longer muted: what [restore] could not do meanwhile. */
    fun unmuted() {
        if (duck?.unmuted() != true) return
        syncVoice()
        Log.i(TAG, "music back to its volume after the phone call")
    }

    /**
     * A volume key while the call has the music down: moves the level it comes back to. True when nothing is left
     * to do for the key, as at the top.
     */
    fun step(up: Boolean): Boolean {
        val level = saved ?: return up && service()?.let { level(it) >= top(it) } == true
        setMusicIndex(level + if (up) 1 else -1)
        return true
    }
}

/** [db] as a player's volume. */
internal fun playerVolume(db: Float): Float = 10f.pow(db / 20f).coerceIn(0f, 1f)
