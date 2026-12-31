package io.github.muserooms.phone.sound

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioManager
import android.util.Log
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.audio.PhoneQuiet
import io.github.muserooms.music.Music
import io.github.muserooms.music.MusicPlayer

/** The Echo Show's music stream and the phone's player, for [PhoneQuiet]. */
internal class PhoneQuietSpeaker(
    private val context: Context,
    private val prefs: SharedPreferences,
    private val audio: AudioManager?,
    private val music: MusicPlayer = Music,
) : PhoneQuiet.Speaker {
    override var muted: Boolean
        get() = prefs.getBoolean(KEY, false)
        set(on) {
            // A fade that is under way would unmute the music again when its level comes back.
            if (on) CallVolume.finishFade()
            prefs.edit().putBoolean(KEY, on).apply()
            CallVolume.mutedForPhone = on
            Log.i(TAG, if (on) "phone busy; music off" else "phone free; music back")
            runCatching {
                audio?.adjustStreamVolume(AudioManager.STREAM_MUSIC,
                    if (on) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE, 0)
            }
            if (!on) CallVolume.unmuted(context)
        }

    private var orders = 0

    override fun pauseMusic(): Boolean {
        val playing = music.pauseForPhone()
        orders = music.orders
        return playing
    }

    override fun resumeMusic() {
        val untouched = orders == music.orders
        Log.i(TAG, if (untouched) "the music plays on" else "the music was changed in the call; left as it is")
        if (untouched) music.resumeAfterPhone()
    }

    private companion object {
        const val TAG = "MuseRoomsPhoneQuiet"
        const val KEY = "ring_muted"
    }
}
