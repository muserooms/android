package io.github.muserooms.audio


/**
 * The music turned down while Muse talks, and the level it comes back to.
 *
 * A phone call mutes the music ([PhoneQuiet]), and muted music reads as 0. A conversation that the phone ends must
 * not take that for a level someone chose, nor touch the music while the phone needs it quiet: the music
 * comes back to its level once the phone is free ([unmuted]).
 */
internal class MusicDuck(private val music: Music) {
    interface Music {
        /** The music's level now; 0 while muted. */
        var level: Int
        /** Muted for the phone. */
        val muted: Boolean
        /** Keeps the level over a restart, or forgets it (null). */
        fun remember(level: Int?, to: Int)
    }

    /** The music's level before it was turned down, while it is down; else null. */
    @Volatile var saved: Int? = null
        private set
    /** The level it was turned down to, to see whether someone changed it since. */
    private var to = -1
    private var backLater = false

    @Synchronized
    fun down(from: Int, to: Int) {
        if (saved != null || to == from) return
        saved = from
        this.to = to
        backLater = false
        music.remember(from, to)
        music.level = to
    }

    /** The owner sets the music while it is down: the level it comes back to. False when it is not down. */
    @Synchronized
    fun change(level: Int): Boolean {
        if (saved == null) return false
        saved = level
        music.remember(level, to)
        return true
    }

    /** Muse is done: the music back to its level, unless someone set another meanwhile. True when that is settled now. */
    @Synchronized
    fun back(): Boolean {
        val level = saved ?: return false
        if (music.muted) { backLater = true; return false }
        saved = null
        backLater = false
        music.remember(null, -1)
        if (music.level == to) music.level = level
        to = -1
        return true
    }

    /** The phone is free and the music can be heard again. */
    @Synchronized
    fun unmuted(): Boolean = backLater && back()
}
