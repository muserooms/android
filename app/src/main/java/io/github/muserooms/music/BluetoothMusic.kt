package io.github.muserooms.music

import io.github.muserooms.audio.CallVolume
import io.github.muserooms.base.HandlerSteps
import io.github.muserooms.base.PreviewSamples
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Music the owner's phone plays through the Echo Show over Bluetooth. The Echo Show is an A2DP sink
 * and AVRCP controller; the Bluetooth app publishes the phone's player as a media browser service.
 * MuseRooms binds to that service, so it needs no notification access to read or control the music.
 *
 * This object only connects the classes that do it to Android and to the rest of the app; [PhoneMusic] puts them
 * together. All Android objects are used on the main thread, except transport calls, which are binder calls.
 */
// It holds only the application context, which lives as long as the process.
@SuppressLint("StaticFieldLeak")
internal object BluetoothMusic {
    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val later = HandlerSteps { main }
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var context: Context? = null
    @Volatile private var sound: MusicSound? = null
    private var link: MusicLink? = null

    private val phone: MusicPhone = MusicPhone(later, object : MusicPhone.Room {
        override fun ready() { link?.recover() }
        override fun changed() = music.publish()
        override fun phone(connected: Boolean) = music.phoneChanged(connected)
        override fun bluetoothOn() = music.connection.reconnectNow()
    })

    private val music: PhoneMusic = PhoneMusic(later, object : PhoneMusic.Device {
        override fun open(events: MusicEvents) = context?.let { BluetoothMusicService(it, main, events) }
        override fun phone(playback: String) = phone.connected(playback)
        override val streaming get() = sound?.streaming
        override val onPhone get() = CallVolume.mutedForPhone
        override val link get() = BluetoothMusic.link
        override val fade = object : MusicOrders.Fade {
            override fun out(playing: () -> Boolean, stop: () -> Unit) {
                val ctx = context ?: return stop()
                CallVolume.fadeOut(ctx, playing, stop)
            }
            override fun cancel() = CallVolume.cancelFade()
        }
        override fun loadArt(uri: String, done: (Bitmap?) -> Unit) {
            val ctx = context ?: return
            io.launch {
                val decoded = MusicArt.decode(ctx, uri)
                main.post { done(decoded) }
            }
        }
    }, SystemClock::elapsedRealtime, Thread::sleep)

    val state: StateFlow<BluetoothMusicState> = music.state
    /** The current track's cover art, when the phone sends one. */
    val art: StateFlow<Bitmap?> = music.art
    /** The music was told to stop here, until it plays again: the room follows at once, while the sound still fades. */
    val stopping: StateFlow<Boolean> = music.orders.stopping
    /** Muse or "Hey Muse, stop" paused the music, until it plays again ([MusicAsked.voicePaused]). */
    val voicePaused: StateFlow<Boolean> = music.asked.voicePaused
    /** When Muse last started or changed the music (elapsedRealtime); the screen shows the card then. */
    val asked: StateFlow<Long> = music.asked.asked
    /** How long the player that was asked for last stays, or null for its usual time. */
    val askedMs: Long? get() = music.asked.askedMs
    val putAway: StateFlow<Long> = music.asked.putAway
    /** When the list was asked for on the screen (media.show_queue); 0: never. */
    val queueAsked: StateFlow<Long> = music.asked.queueAsked
    /** Counts what the owner or Muse did with the music here, to see whether they did since. */
    val orders: Int get() = music.orders.count

    fun start(ctx: Context) {
        val app = ctx.applicationContext
        main.post {
            if (context != null) return@post
            context = app
            phone.registerReceiver(app)
            sound = MusicSound(app, main, music::publish)
            link = MusicLink(app, main) { phone.sink }
            phone.ensureSink(app)
            music.connection.connect()
        }
    }

    /** Runs a media command on the phone's music; null when no phone is connected ([MusicCommands.execute]). */
    fun execute(name: String, params: JSONObject): JSONObject? = music.commands.execute(name, params)

    /** Shows the player for [ms] (its usual time when null), in a conversation too. False when no phone's music is there. */
    fun showPlayer(ms: Long? = null): Boolean = music.commands.showPlayer(ms)

    /** Puts the player away. */
    fun hidePlayer() = music.asked.hidePlayer()

    /** The card's buttons. */
    fun togglePlay() = music.orders.togglePlay()
    fun next() = music.orders.next()
    fun previous() = music.orders.previous()

    /** A phone call begins. True when the music played, also when the phone itself stopped it just now for the call. */
    fun pauseForPhone(): Boolean = music.orders.pauseForPhone()
    fun resumeAfterPhone() = music.orders.resumeAfterPhone()

    fun renewLinkNow() = music.renewal.now()

    /** Shows a made-up track for an adb UI preview, or with null ends it ([PhoneMusic.previewForUi]). */
    fun previewForUi(samples: PreviewSamples?) = music.previewForUi(samples)
}
