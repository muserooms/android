package io.github.muserooms.audio

import android.content.Context

/** The music's level on the disk while the app has it down, so that a restart in the middle still brings it back. */
internal class KeptMusicLevel(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("call_volume", Context.MODE_PRIVATE)

    /** Turned down for a call from [level] to [to]; null once it is back. */
    fun ducked(level: Int?, to: Int) {
        val edit = prefs.edit()
        if (level == null) edit.remove(SAVED).remove(DUCKED_TO) else edit.putInt(SAVED, level).putInt(DUCKED_TO, to)
        edit.apply()
    }

    /** The level before the call and the one it was turned down to, or null; asked once, then forgotten. */
    fun takeDucked(): Pair<Int, Int>? {
        val level = prefs.getInt(SAVED, -1)
        if (level < 0) return null
        val to = prefs.getInt(DUCKED_TO, -1)
        ducked(null, to)
        return level to to
    }

    /** Fading out from [level]; null once it is back. */
    fun faded(level: Int?) {
        prefs.edit().apply { if (level == null) remove(FADED_FROM) else putInt(FADED_FROM, level) }.apply()
    }

    /** The level before a fade that did not end, or null; asked once, then forgotten. */
    fun takeFaded(): Int? = prefs.getInt(FADED_FROM, -1).takeIf { it > 0 }?.also { faded(null) }

    /** True the first time only: the music has not yet made room for the voice above it ([CallVolume.makeRoom]). */
    fun firstForRoom(): Boolean {
        if (prefs.getBoolean(ROOM, false)) return false
        prefs.edit().putBoolean(ROOM, true).apply()
        return true
    }

    private companion object {
        const val SAVED = "saved"
        const val DUCKED_TO = "ducked_to"
        const val FADED_FROM = "faded_from"
        const val ROOM = "voice_above_music"
    }
}
