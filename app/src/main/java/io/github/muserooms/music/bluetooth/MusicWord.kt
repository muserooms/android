package io.github.muserooms.music.bluetooth

import android.media.session.PlaybackState
import io.github.muserooms.base.MainSteps

/**
 * What to believe of the phone's word on its playing. It comes seconds late, and can stay at an old one for good, so
 * what was asked for here ([expect]) and whether the sound comes in ([MusicStream]) are weighed against it.
 *
 * [again] has the music looked at anew. All on the main thread, except [expect].
 */
internal class MusicWord(private val later: MainSteps, private val now: () -> Long, private val again: () -> Unit) {
    /** What to show. [stuck]: the phone says that it plays while no sound comes, so its word is an old one. */
    data class Heard(
        val playback: String, val positionMs: Long? = null, val positionAt: Long = 0L, val speed: Float = 1f, val stuck: Boolean = false,
    )

    private val clock = PlayClock()
    private val stream = MusicStream()
    /** What was asked for here last, and when, until [doubt]. */
    private var expected: Pair<String, Long>? = null
    private val doubt = Runnable { expected = null; again() }
    /** When the phone last said something. While it plays, Android moves the state's own time on without it. */
    var saidAt = 0L
        private set
    /** The sound has gone another way than the phone's last word, so its position is no longer known. */
    private var astray = false
    /** Looks again once the sound is sure. */
    private val listen = Runnable { again() }

    /** The phone said something. */
    fun said() {
        saidAt = now()
        astray = false
    }

    /** The phone's session is gone. */
    fun lost() = clock.reset()

    /** The phone takes seconds to do and to say it: until then the screen shows what was asked for. */
    fun expect(playback: String) = later.post {
        expected = playback to now()
        later.cancel(doubt)
        later.after(EXPECT_MS, doubt)
        again()
    }

    /**
     * [claimed] is what the phone says ([report]) by name, [streaming] whether its sound comes in, or null when that
     * cannot be told. [session]: the phone's player is there.
     */
    fun hear(claimed: String, report: PlaybackReport?, lengthMs: Long?, streaming: Boolean?, session: Boolean, now: Long): Heard {
        val time = report?.takeIf { it.positionMs >= 0L && it.state != PlaybackState.STATE_NONE }?.let {
            clock.report(it.positionMs, it.at, it.speed, it.state == PlaybackState.STATE_FAST_FORWARDING)
        }
        val known = stream.follow(claimed, saidAt, streaming, now)
        val heard = expected?.takeIf { it.second > saidAt && session }?.first ?: known
        if (heard != claimed) astray = true
        later.cancel(listen)
        // The sound and the phone's word differ, and it is not sure yet which is right.
        if (known == claimed && streaming != null && streaming != (claimed == "playing")) later.after(MusicStream.SURE_MS + 50, listen)
        return Heard(
            playback = heard,
            // Unknown rather than wrong: a phone that went quiet would leave it at the end for good.
            positionMs = time?.positionMs?.takeIf { !astray && (lengthMs == null || it <= lengthMs + PAST_END_MS) },
            positionAt = time?.at ?: 0L,
            speed = time?.speed?.takeIf { it != 0f } ?: 1f,
            stuck = known == "paused" && claimed == "playing",
        )
    }

    private companion object {
        /** The iPhone's sound stops up to seven seconds after it is told to, and MusicStream takes its time. */
        const val EXPECT_MS = 12_000L
        /** A track's end and the phone's word on the next one are this far apart at most. */
        const val PAST_END_MS = 5_000L
    }
}
