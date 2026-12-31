package io.github.muserooms.ui.standby

import io.github.muserooms.music.BluetoothMusicModel
import io.github.muserooms.music.BluetoothMusicState
import io.github.muserooms.room.Widget
import io.github.muserooms.state.CallPhase
import io.github.muserooms.ui.MusicHold
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The now-playing card's name in the stack; widget names Muse gives cannot hold "#". */
internal const val NOW_PLAYING_NAME = "#now_playing"

/** The music card, as [MusicFront] turns its pages. */
internal interface MusicPage {
    /** The playlist shows in place of the track's details; back to the track after a minute untouched. */
    var queueShown: Boolean
    /** Fills the card from the phone's music. */
    fun bind()
}

/** When the music card comes to the front of the home screen, and when it goes again. [clock] is elapsedRealtime. */
internal class MusicFront(
    private val music: MusicSource,
    private val widgets: WidgetSource,
    private val home: HomeScreen,
    private val look: HomeLook,
    private val page: MusicPage,
    cacheDir: File,
    private val scope: CoroutineScope,
    private val clock: () -> Long,
) {
    // The card is drawn natively and kept up to date by NowPlayingCard.bind, so its stamp never changes.
    private val nowPlayingEntry = Widget(NOW_PLAYING_NAME, File(cacheDir, "now-playing"), html = false,
        from = null, to = null, stamp = 0L)
    /** Until when the music card stays at the front by itself (elapsedRealtime). */
    private var frontUntil = 0L
    /** The card's time was given in a conversation: it does not wait for the end of it. */
    private var fromCall = false
    private val away = Runnable { goAway() }
    /** When the phone's music last stopped, for Muse's music loop to ride out a short stop. */
    private var stoppedAt = -MUSIC_LOOP_GRACE_MS
    private var wasPlaying = false
    private var lastTrack: String? = null

    /**
     * The iPhone sends its ringtone as Bluetooth music: from a ring until music starts again after
     * the call, the phone's playback is not shown as music (no card, no line, no music loop).
     */
    private val hold = MusicHold(clock)
    val hidden: Boolean get() = hold.held || home.ringShown || home.state.phoneCalls.busy

    /** True when the phone just became free of a call: look again after [MusicHold.SETTLED_MS]. */
    fun followPhone(busy: Boolean): Boolean = hold.follow(busy)

    /** Muse's loop for music fits the room now. Stopped from here, it is not a notification's sound: the loop ends as the music fades. */
    val playsInRoom: Boolean get() = !music.stopping && (music.state.let { it.active && it.playback == "playing" } ||
        clock() - stoppedAt < MUSIC_LOOP_GRACE_MS) && !hidden

    /** Why the card is or is not at the front, for the debug log. */
    val trace: String get() = "front=${frontUntil - clock()} play=${music.state.playback} active=${music.state.active}"

    /**
     * The track playing from the phone, for the notice line while the scene is in the centre
     * (no card shown): "title · artist". Empty otherwise.
     */
    fun notice(): String {
        if (home.widgetShown != null || hidden) return ""
        val now = clock()
        // The card is due: no track on the line meanwhile, even in a gap between its updates.
        if (now < frontUntil && !look.centre) return ""
        val s = music.state
        if (!BluetoothMusicModel.playingNow(s, now)) return ""
        val title = s.title?.trim().orEmpty().ifEmpty { return "" }
        return listOfNotNull(title, s.artist?.trim()?.takeIf { it.isNotEmpty() }).joinToString("  ·  ")
    }

    /** The music card to the front for [ms], over a look chosen earlier. */
    fun bring(ms: Long = BluetoothMusicModel.CARD_FRONT_MS) {
        frontUntil = clock() + ms
        fromCall = false
        look.centre = false; look.side = null; look.pick = null
        if (home.talkLook) home.leaveTalkLook()
        home.removeCallbacks(away)
        home.postDelayed(away, ms + 50)
    }

    /** Its time is up: back to the centre, unless the owner is still using the card. */
    private fun goAway() {
        val now = clock()
        // Not while a call is on: "Hey Muse, 次の曲" near the end would send the card away and bring it back.
        if (home.state.callPhase != CallPhase.IDLE) {
            if (fromCall && home.callEngaged) return
            frontUntil = now + CALL_WAIT_MS + 50
            home.removeCallbacks(away)
            home.postDelayed(away, CALL_WAIT_MS)
            return
        }
        // The line may name the track again now.
        if (home.widgetShown?.name != NOW_PLAYING_NAME || look.pick != null) { home.updateWidget(); home.render(); return }
        val idle = now - home.lastInteractionMs
        if (idle < BluetoothMusicModel.CARD_FRONT_MS) {
            frontUntil = home.lastInteractionMs + BluetoothMusicModel.CARD_FRONT_MS
            home.postDelayed(away, BluetoothMusicModel.CARD_FRONT_MS - idle + 50)
            home.updateWidget()
            return
        }
        page.queueShown = false
        look.centre = true
        home.lastInteractionMs = now
        home.updateWidget()
    }

    /** The owner put the player away in a conversation: the time given there is over too. */
    fun endCallTime() {
        if (fromCall) frontUntil = 0L
    }

    /**
     * The phone's Bluetooth music as an entry of the left stack. [front]: whether it comes to the
     * front by itself, while it plays and for a while after (not after Muse paused it). Otherwise
     * it stays in the left stack while the phone is connected, to play from the screen.
     */
    fun entry(front: Boolean = true): Widget? {
        if (front && hidden) return null
        val s = music.state
        val shown = if (front) BluetoothMusicModel.cardFront(s, clock(), frontUntil) &&
            !(music.voicePaused && s.playback != "playing")
        else s.active
        return if (shown) nowPlayingEntry else null
    }

    /** The player was put away ([at], 0 before the first time). */
    fun onPutAway(at: Long) {
        if (at == 0L) return
        endCallTime()
        if (home.callEngaged) home.putPlayerAwayInCall()
        else if (home.widgetShown?.name == NOW_PLAYING_NAME) {
            look.pick = null; page.queueShown = false; look.centre = true; home.lastInteractionMs = at
        }
        home.updateWidget()
    }

    /** The phone's music changed. */
    fun onState(s: BluetoothMusicState) {
        // Music starting puts its card at the front: drop a page the owner flipped to earlier.
        val playing = s.active && s.playback == "playing"
        val track = BluetoothMusicModel.trackKey(s)
        val newTrack = playing && wasPlaying && track != null && lastTrack != null && track != lastTrack
        hold.onMusic(playing)
        if ((playing && !wasPlaying || newTrack) && !hidden) {
            look.pick = null; page.queueShown = false
            // Started from the phone too: the card comes forward over a centre look left by a voice pause,
            // for a while; then the scene comes back to the centre.
            if (!home.callEngaged && music.voicePaused.not()) bring()
        }
        if (track != null) lastTrack = track
        // The iPhone stops its music for a moment to play a notification's sound: Muse's
        // music loop keeps on for a while, so the room does not jump back and forth.
        if (wasPlaying && !playing) {
            stoppedAt = clock()
            scope.launch { delay(MUSIC_LOOP_GRACE_MS + 50L); home.render() }
        }
        // Muse's music loop, when it has one, starts and stops with the music; the notice
        // line names the track.
        if (playing != wasPlaying || newTrack) home.render()
        wasPlaying = playing
        page.bind()
        home.updateWidget()
    }

    /** "プレイリストを開いて": the card comes forward on its list page. */
    fun onQueueAsked(at: Long) {
        if (at == 0L) return
        hold.release()
        if (home.callEngaged) home.showPlayerInCall()
        else {
            bring()
            home.lastInteractionMs = clock()
        }
        page.queueShown = true
        page.bind()
        home.updateWidget()
    }

    /** Muse paused the music: the card goes and the scene comes back to the centre. */
    fun onVoicePaused(paused: Boolean) {
        if (paused && home.widgetShown?.name == NOW_PLAYING_NAME) {
            look.pick = null
            look.side = null
            if (home.talkLook) home.leaveTalkLook()
            // The centre, not the next widget in line, for a while (as after a drag there).
            look.centre = true
            home.lastInteractionMs = clock()
        }
        home.updateWidget()
    }

    /** Muse played or changed the music: its card comes to the front, in a call too. */
    fun onAsked(at: Long) {
        if (at == 0L) return
        hold.release()
        look.pick = null
        page.queueShown = false
        // A look the owner chose earlier (centre, the talk card) gives way to the card,
        // and so does a left widget shown by name before: the music was asked for last.
        val askedMs = music.askedMs
        // Asked for by name in a conversation, it stays for its time also when that ends first.
        if (!home.callEngaged || askedMs != null) {
            bring(askedMs ?: BluetoothMusicModel.CARD_FRONT_MS)
            fromCall = home.callEngaged
            val shown = widgets.askedName
            if (shown != null && (askedMs != null || widgets.all.firstOrNull { it.name == shown }?.right != true)) widgets.hideAsked()
        }
        // Another request while the card shows keeps it up a while longer.
        if (home.callEngaged) home.showPlayerInCall()
        home.updateWidget()
    }

    private companion object {
        /** How often the card, due to go during a call, looks again whether the call is over. */
        const val CALL_WAIT_MS = 3_000L
        /** How long Muse's music loop rides out the phone's music stopping (a notification's sound). */
        const val MUSIC_LOOP_GRACE_MS = 4000L
    }
}
