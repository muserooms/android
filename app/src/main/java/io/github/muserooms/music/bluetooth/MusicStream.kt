package io.github.muserooms.music.bluetooth

/**
 * Whether the phone's music really plays. The phone's word can stay at "playing" or "paused" for good, as after a
 * phone call, so once the sound has said otherwise for [SURE_MS] it has the say. Pure; call it from one thread.
 */
internal class MusicStream {
    private var sound: Boolean? = null
    private var since = 0L

    /**
     * [claimed]: what the phone said last, at [saidAt]. [streaming]: whether its sound comes in, or null when that
     * cannot be told. A new word of the phone gives the sound [SURE_MS] to follow.
     */
    fun follow(claimed: String, saidAt: Long, streaming: Boolean?, now: Long): String {
        if (streaming != sound) { sound = streaming; since = now }
        val sure = now - maxOf(since, saidAt) >= SURE_MS
        return when {
            streaming == false && claimed == "playing" && sure -> "paused"
            // Sound that ran on from before the pause is only its end.
            streaming == true && (claimed == "paused" || claimed == "stopped") && since > saidAt && sure -> "playing"
            else -> claimed
        }
    }

    companion object {
        /** Longer than the gap when a track starts or changes, and than a sound of the phone's own. */
        const val SURE_MS = 2_500L
    }
}
