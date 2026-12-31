package io.github.muserooms.music

import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.PlaybackState
import io.github.muserooms.base.MainSteps
import io.github.muserooms.music.bluetooth.AudioPhone
import io.github.muserooms.music.bluetooth.MusicBinding
import io.github.muserooms.music.bluetooth.MusicControls
import io.github.muserooms.music.bluetooth.MusicEvents
import io.github.muserooms.music.bluetooth.MusicFolders
import io.github.muserooms.music.bluetooth.MusicOrders
import io.github.muserooms.music.bluetooth.MusicReading
import io.github.muserooms.music.bluetooth.MusicRenewal
import io.github.muserooms.music.bluetooth.MusicSession
import io.github.muserooms.music.bluetooth.MusicTrack
import io.github.muserooms.music.bluetooth.PhoneMusic
import io.github.muserooms.music.bluetooth.PlaybackReport

/** The main thread with a clock of its own: steps run in [pass], when their time has come. */
internal class FakeSteps : MainSteps {
    private class Step(val at: Long, val what: Runnable)
    private val steps = mutableListOf<Step>()
    var now = 1_000_000L
        private set

    override fun post(step: Runnable) = after(0, step)
    override fun after(ms: Long, step: Runnable) { steps += Step(now + ms, step) }
    override fun cancel(step: Runnable) { steps.removeAll { it.what === step } }

    fun pass(ms: Long = 0) {
        val until = now + ms
        while (true) {
            val next = steps.filter { it.at <= until }.minByOrNull { it.at } ?: break
            steps.remove(next)
            now = maxOf(now, next.at)
            next.what.run()
        }
        now = until
    }
}

/** A bitmap that is only itself. The test's Android has the class, but nothing that makes one. */
internal fun picture(): Bitmap = Bitmap::class.java.getDeclaredConstructor().apply { isAccessible = true }.newInstance()

internal class FakeTrack(
    private val texts: Map<String, String> = emptyMap(),
    private val length: Long = 0L,
    private val pictures: Map<String, Bitmap> = emptyMap(),
    override val shownTitle: String? = null,
    override val icon: Bitmap? = null,
    override val iconUri: String? = null,
) : MusicTrack {
    override fun text(key: String) = texts[key]
    override fun number(key: String) = if (key == MediaMetadata.METADATA_KEY_DURATION) length else 0L
    override fun picture(key: String) = pictures[key]
}

internal fun song(title: String, artist: String = "Band", length: Long = 200_000L, art: String? = null) = FakeTrack(
    mapOf(MediaMetadata.METADATA_KEY_TITLE to title, MediaMetadata.METADATA_KEY_ARTIST to artist) +
        listOfNotNull(art?.let { MediaMetadata.METADATA_KEY_ALBUM_ART_URI to it }),
    length,
)

/** The phone's player. Its words reach the app only with [FakeDevice.says] and the like. */
internal class FakeSession : MusicSession, MusicControls {
    var track: MusicTrack? = null
    var playback: PlaybackReport? = null
    var queue = emptyList<QueueEntry>()
    var followed = false
    /** The buttons pressed, in order. */
    val pressed = mutableListOf<String>()
    /** What the phone does about a button. */
    var onPress: (String) -> Unit = {}
    private fun press(button: String) { pressed += button; onPress(button) }

    override val controls: MusicControls get() = this
    override fun follow() { followed = true }
    override fun unfollow() { followed = false }
    override fun read() = MusicReading(track, playback, queue, null)
    override fun play() = press("play")
    override fun pause() = press("pause")
    override fun next() = press("next")
    override fun previous() = press("previous")
    override fun playQueueItem(id: Long) = press("queue $id")
    override fun playMediaId(id: String) = press("media $id")
}

/** A connection to the media service, with its folders. */
internal class FakeBinding(private val player: FakeSession?) : MusicBinding {
    var open = true
    override var connected = false
    override val root = "root"
    /** Who waits for what is in a folder. */
    val folders = mutableMapOf<String, (List<MusicFolders.Item>) -> Unit>()

    override fun connect() = Unit
    override fun session(): MusicSession = player ?: throw IllegalStateException("no session")
    override fun disconnect() { open = false; connected = false }
    override fun subscribe(id: String, loaded: (List<MusicFolders.Item>) -> Unit) { folders[id] = loaded }
    override fun unsubscribe(id: String) { folders.remove(id) }
}

/** The Echo Show, with an iPhone that a test plays the part of. */
internal class FakeDevice(private val steps: FakeSteps) : PhoneMusic.Device, MusicOrders.Fade, MusicRenewal.Link {
    val player = FakeSession()
    /** Every connection made so far. */
    val bindings = mutableListOf<FakeBinding>()
    lateinit var events: MusicEvents
        private set
    var connectedPhone = AudioPhone(true, "iPhone")
    override var streaming: Boolean? = null
    override var onPhone = false
    override val link: MusicRenewal.Link get() = this
    override val fade: MusicOrders.Fade get() = this
    /** How long the music takes to fade. */
    var fadeMs = 0L
    private var fading: Runnable? = null
    /** The covers being read, each with who waits for it. */
    val covers = mutableListOf<Pair<String, (Bitmap?) -> Unit>>()
    override var ready = true
    /** How often the phone's music was connected anew. */
    var renewed = 0

    override fun open(events: MusicEvents) = FakeBinding(player).also { bindings += it; this.events = events }
    override fun phone(playback: String) = connectedPhone
    override fun out(playing: () -> Boolean, stop: () -> Unit) {
        val end = Runnable { fading = null; stop() }
        fading = end
        steps.after(fadeMs, end)
    }
    override fun cancel() { fading?.let(steps::cancel); fading = null }
    override fun loadArt(uri: String, done: (Bitmap?) -> Unit) { covers += uri to done }
    override fun renew(then: () -> Unit) { renewed++; steps.after(5_000, Runnable(then)) }

    /** The media service answers the last connection. */
    fun answers() { bindings.last().connected = true; events.connected() }

    /** The phone says that it plays, or not, at [positionMs]. */
    fun says(state: Int, positionMs: Long = 0L, speed: Float = if (state == PlaybackState.STATE_PLAYING) 1f else 0f) {
        player.playback = PlaybackReport(state, positionMs, steps.now, speed)
        events.said()
    }

    fun plays(positionMs: Long = 0L) = says(PlaybackState.STATE_PLAYING, positionMs)
    fun pauses(positionMs: Long = 0L) = says(PlaybackState.STATE_PAUSED, positionMs)

    /** The phone names the track. */
    fun names(track: MusicTrack?) { player.track = track; events.changed() }
}

/** The phone's music with an iPhone connected; not playing yet. */
internal class MusicRig {
    val steps = FakeSteps()
    val device = FakeDevice(steps)
    val music = PhoneMusic(steps, device, { steps.now }, { steps.pass(it) }, ::picture)
    val state get() = music.state.value
    /** Where the card shows the track to be now. */
    val position get() = MusicModel.position(state, steps.now)

    init { music.connection.connect(); device.answers() }

    fun pass(ms: Long = 0) = steps.pass(ms)
}
