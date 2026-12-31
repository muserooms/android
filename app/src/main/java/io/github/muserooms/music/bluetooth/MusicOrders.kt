package io.github.muserooms.music.bluetooth

import io.github.muserooms.music.MusicAsked
import io.github.muserooms.music.MusicCommands
import io.github.muserooms.music.MusicModel
import io.github.muserooms.music.MusicState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Starts and stops the phone's music from here: by the card's buttons, by Muse ([MusicCommands]) and around a phone
 * call. Remembers what stopped it. The orders come from any thread; [follow] runs on the main thread.
 */
internal class MusicOrders(
    private val state: StateFlow<MusicState>,
    private val session: () -> MusicSession?,
    private val asked: MusicAsked,
    private val renewal: MusicRenewal,
    private val fade: Fade,
    /** Has the screen show this playback until the phone says so. */
    private val expect: (String) -> Unit,
    /** Whether the music sounds, or null when that cannot be told. */
    private val streaming: () -> Boolean?,
    private val now: () -> Long,
) {
    /** The music's volume, going down to nothing. */
    interface Fade {
        /** Fades the music out, then runs [stop], which stops the player; [playing] tells when it did. */
        fun out(playing: () -> Boolean, stop: () -> Unit)
        /** No fade may stop the music or keep it down. */
        fun cancel()
    }

    /** Counts what the owner or Muse did with the music here, to see whether they did since. */
    @Volatile var count = 0
        private set
    private val _stopping = MutableStateFlow(false)
    /** The music was told to stop here, until it plays again: the room follows at once, while the sound still fades. */
    val stopping: StateFlow<Boolean> = _stopping
    /** When the music last stopped without a word from here (elapsedRealtime). */
    @Volatile private var stoppedAt: Long? = null
    private var countBefore = 0
    /** Since when it plays (elapsedRealtime), or null. */
    @Volatile private var playsSince: Long? = null

    /** It plays, as far as anybody here knows: nobody told it to stop. */
    val playsOn: Boolean get() = state.value.playback == "playing" && !_stopping.value

    fun counted() { count++ }

    fun play(s: MusicSession) {
        _stopping.value = false
        fade.cancel()
        s.controls.play()
        expect("playing")
    }

    /** Fades the music out, as a sudden silence startles. */
    fun pause(s: MusicSession) {
        _stopping.value = true
        // Its sound goes on after the screen says paused.
        fade.out({ streaming() ?: (state.value.playback == "playing") }) {
            s.controls.pause()
            expect("paused")
        }
    }

    /** The card's play/pause button. */
    fun togglePlay() {
        val s = session() ?: return
        counted()
        if (playsOn) pause(s) else { asked.voicePaused.value = false; play(s) }
    }

    fun next() { counted(); session()?.controls?.next() }
    fun previous() { counted(); session()?.controls?.previous() }

    /** A phone call begins. True when the music played, also when the phone itself stopped it just now for the call. */
    fun pauseForPhone(): Boolean {
        val c = session() ?: return false
        val s = state.value
        if (!s.active) return false
        val now = now()
        if (s.playback == "playing") {
            pause(c)
            // What began only now is the ringtone, which the iPhone sends as music.
            return playsSince?.let { now - it > MusicModel.PLAYING_GAP_MS } == true
        }
        val at = stoppedAt ?: return false
        return now - at < MusicModel.PLAYING_GAP_MS
    }

    /** Said even if the phone seems to play already: its last word can be from before the call. */
    fun resumeAfterPhone() {
        if (!state.value.active) return
        _stopping.value = false
        fade.cancel()
        renewal.play {
            session()?.controls?.play()
            expect("playing")
        }
    }

    /** The screen now shows [playback] instead of [was]. */
    fun follow(was: String, playback: String, now: Long) {
        val plays = playback == "playing"
        // Played again (from the phone too): the card may come forward again.
        if (plays && was != "playing") { asked.voicePaused.value = false; _stopping.value = false }
        if (was == "playing" && !plays) stoppedAt = now.takeIf { count == countBefore }
        if (plays) countBefore = count
        playsSince = if (plays) playsSince ?: now else null
    }
}
