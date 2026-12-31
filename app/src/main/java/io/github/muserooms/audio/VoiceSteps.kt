package io.github.muserooms.audio


/**
 * Which step of the voice stream goes with each level of the music. The voice stream has few steps (5 on an Echo
 * Show, up to 21 dB apart) and the music 15, so the sound itself is trimmed for what is between them. The voice is
 * as loud as the music would be [ABOVE_MUSIC] higher: songs are made loud, and at an even level they drown it. Pure.
 *
 * [musicDb]: the music's loudness at each level. [voiceDb]: the voice stream's, from its step [least] on. Null where
 * Android does not tell.
 */
internal class VoiceSteps(val musicDb: List<Float?>, private val voiceDb: List<Float?>, private val least: Int) {
    /** The step to set, and what the sound is turned up (or down) by to be as loud as it should. */
    data class Step(val index: Int, val trimDb: Float)

    /**
     * For a voice, Muse's or a caller's: a step with [ROOM_DB] to spare, so that the voice can be made louder than the music's level without
     * being cut off at the top. Near the top there is less.
     */
    fun of(music: Int): Step {
        val want = wanted(music) ?: return Step(byShare(music), 0f)
        val index = known().firstOrNull { it.second >= want + ROOM_DB } ?: known().last()
        return Step(index.first, want - index.second)
    }

    /** How loud the voice is with the music at [music]. */
    fun voiceLoudness(music: Int): Float? = musicDb.getOrNull(above(music))

    private fun above(music: Int) = minOf(music + ABOVE_MUSIC, musicDb.size - 1)

    private fun known(): List<Pair<Int, Float>> = voiceDb.mapIndexedNotNull { i, db -> db?.let { least + i to it } }

    /** Not below the voice's lowest step: Muse is heard a little with the music at 0. */
    private fun wanted(music: Int): Float? {
        val db = voiceLoudness(music) ?: return null
        return maxOf(db, known().firstOrNull()?.second ?: return null)
    }

    private fun byShare(music: Int): Int {
        val most = least + voiceDb.size - 1
        val musicMax = musicDb.size - 1
        return if (musicMax <= 0) most else ((above(music) * most + musicMax / 2) / musicMax).coerceIn(least, most)
    }

    companion object {
        const val ROOM_DB = 10f
        /** In levels of the music. The music's top level is lower by as much ([CallVolume.top]). */
        const val ABOVE_MUSIC = 1
    }
}
