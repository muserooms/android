package io.github.muserooms.music

import android.graphics.Bitmap
import io.github.muserooms.music.bluetooth.BluetoothMusic
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject

/** The music this device plays, wherever it comes from. The rest of the app knows only this. */
internal interface MusicPlayer {
    val state: StateFlow<MusicState>
    /** The current track's cover art, when there is one. */
    val art: StateFlow<Bitmap?>
    /** The music was told to stop here, until it plays again: the room follows at once, while the sound still fades. */
    val stopping: StateFlow<Boolean>
    /** Muse or "Hey Muse, stop" paused the music, until it plays again ([MusicAsked.voicePaused]). */
    val voicePaused: StateFlow<Boolean>
    /** When Muse last started or changed the music (elapsedRealtime); the screen shows the card then. */
    val asked: StateFlow<Long>
    /** How long the player that was asked for last stays, or null for its usual time. */
    val askedMs: Long?
    val putAway: StateFlow<Long>
    /** When the list was asked for on the screen (media.show_queue); 0: never. */
    val queueAsked: StateFlow<Long>
    /** Counts what the owner or Muse did with the music here, to see whether they did since. */
    val orders: Int

    /** Runs a media command; null when there is no music to control ([MusicCommands.execute]). */
    fun execute(name: String, params: JSONObject): JSONObject?
    /** Shows the player for [ms] (its usual time when null), in a conversation too. False when there is no music to show. */
    fun showPlayer(ms: Long? = null): Boolean
    fun hidePlayer()

    /** The card's buttons. */
    fun togglePlay()
    fun next()
    fun previous()

    /** A phone call begins. True when the music played, also when the phone itself stopped it just now for the call. */
    fun pauseForPhone(): Boolean
    fun resumeAfterPhone()
}

/** The player in use. The phone's music over Bluetooth is the only one so far. */
internal object Music : MusicPlayer by BluetoothMusic
