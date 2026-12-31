package io.github.muserooms.music.bluetooth

import android.graphics.Bitmap
import io.github.muserooms.base.MainSteps
import io.github.muserooms.base.PreviewSamples
import io.github.muserooms.music.MusicAsked
import io.github.muserooms.music.MusicCommands
import io.github.muserooms.music.MusicModel
import io.github.muserooms.music.MusicPreview
import io.github.muserooms.music.MusicState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

/**
 * The phone's music as the screen shows it: puts together what the phone says ([MusicConnection]), what to believe of
 * it ([MusicWord]), the cover art and what is done with the music here. Android's side of it is in [Device].
 */
internal class PhoneMusic(
    private val later: MainSteps,
    private val device: Device,
    private val now: () -> Long,
    sleep: (Long) -> Unit,
    private val previewArt: () -> Bitmap = MusicPreview::art,
) {
    /** The Echo Show, as the phone's music needs it. */
    interface Device {
        /** A new connection to the Bluetooth app's media service, or null before the app has started. */
        fun open(events: MusicEvents): MusicBinding?
        /** The phone connected as an audio source, while its player says [playback]. */
        fun phone(playback: String): AudioPhone
        /** Whether the phone's music sounds, or null when that cannot be told. */
        val streaming: Boolean?
        /** A phone call is on. */
        val onPhone: Boolean
        val link: MusicRenewal.Link?
        val fade: MusicOrders.Fade
        /** Reads the cover art at [uri] off the main thread, and gives it to [done] on it. */
        fun loadArt(uri: String, done: (Bitmap?) -> Unit)
    }

    private val _state = MutableStateFlow(MusicState())
    val state: StateFlow<MusicState> = _state
    private val _art = MutableStateFlow<Bitmap?>(null)
    /** The current track's cover art, when the phone sends one. */
    val art: StateFlow<Bitmap?> = _art

    private val word = MusicWord(later, now, ::publish)
    private val folders = MusicFolders(::publish)
    private val cover = MusicArt(device::loadArt, ::setArt)
    val renewal = MusicRenewal(later, { device.link }, { device.onPhone }, { device.streaming }, ::publish)
    val connection = MusicConnection(later, folders, device::open, object : MusicConnection.Room {
        override fun said() { word.said(); publish() }
        override fun changed() = publish()
        override fun lost() { word.lost(); publish() }
    })
    val asked = MusicAsked(now)
    val orders = MusicOrders(_state, { connection.session }, asked, renewal, device.fade, word::expect, { device.streaming }, now)
    val commands = MusicCommands(_state, { connection.session }, orders, asked, now, sleep)

    /** A phone's audio or remote control connected, or did not stay so. */
    fun phoneChanged(connected: Boolean) {
        // A phone that left takes its folders with it; one that came brings new ones.
        if (connected) connection.reconnectNow() else connection.readFolders()
    }

    /** True while an adb UI preview shows a sample track; real updates wait until it ends. */
    @Volatile private var previewing = false

    /**
     * Shows a made-up track on the now-playing card for an adb UI preview ([samples]), or ends the
     * preview and shows the real state again. Nothing is sent to a phone.
     */
    fun previewForUi(samples: PreviewSamples?) {
        val was = previewing
        previewing = samples != null
        if (samples == null) {
            // Only after its own preview, and the real cover is read again: other previews end here too.
            if (was) { cover.forget(); _art.value = null; publish() }
            return
        }
        _state.value = MusicPreview.state(samples, now())
        _art.value = previewArt()
    }

    /** Reads the phone's player and shows it. On the main thread. */
    fun publish() {
        if (previewing) return
        val reading = connection.session?.read()
        val claimed = MusicModel.playbackName(reading?.playback?.state)
        val phone = device.phone(claimed)
        val now = now()
        val heard = word.hear(claimed, reading?.playback, reading?.track?.lengthMs, device.streaming, reading != null, now)
        renewal.follow(heard.stuck, word.saidAt, now)
        val next = musicState(reading, phone, heard, _art.value != null, folders.queue)
        val was = _state.value.playback
        _state.update { MusicModel.advance(it, next, now) }
        orders.follow(was, next.playback, now)
        cover.follow(if (next.active) reading?.track else null)
    }

    private fun setArt(bitmap: Bitmap?) {
        // A cover that was still on its way when a preview began: read again after it.
        if (previewing) return
        _art.value = bitmap
        _state.update { it.copy(hasArt = bitmap != null) }
    }
}
