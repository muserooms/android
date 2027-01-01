package io.github.muserooms.music.bluetooth

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.base.HandlerSteps
import io.github.muserooms.base.PreviewSamples
import io.github.muserooms.music.MusicFade
import io.github.muserooms.music.MusicPlayer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
internal object BluetoothMusic : MusicPlayer {
    private val main by lazy { Handler(Looper.getMainLooper()) }
    private val later = HandlerSteps { main }
    private val io = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var context: Context? = null
    @Volatile private var sound: MusicSound? = null
    private var link: MusicLink? = null
    @Volatile private var volume: CallVolume? = null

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
        override val onPhone get() = volume?.mutedForPhone == true
        override val link get() = BluetoothMusic.link
        override val fade = object : MusicFade {
            override fun out(playing: () -> Boolean, stop: () -> Unit) {
                volume?.fadeOut(playing, stop) ?: stop()
            }
            override fun cancel() { volume?.cancelFade() }
        }
        override fun loadArt(uri: String, done: (Bitmap?) -> Unit) {
            val ctx = context ?: return
            io.launch {
                val decoded = MusicArt.decode(ctx, uri)
                main.post { done(decoded) }
            }
        }
    }, SystemClock::elapsedRealtime, Thread::sleep)

    override val state = music.state
    override val art = music.art
    override val stopping = music.orders.stopping
    override val voicePaused = music.asked.voicePaused
    override val asked = music.asked.asked
    override val askedMs get() = music.asked.askedMs
    override val putAway = music.asked.putAway
    override val queueAsked = music.asked.queueAsked
    override val orders get() = music.orders.count

    fun start(ctx: Context, volume: CallVolume) {
        val app = ctx.applicationContext
        main.post {
            if (context != null) return@post
            context = app
            this.volume = volume
            phone.registerReceiver(app)
            sound = MusicSound(app, main, music::publish)
            link = MusicLink(app.getSharedPreferences("bluetooth_music", Context.MODE_PRIVATE), later, SystemClock::elapsedRealtime) { phone.sink?.let(::BluetoothSink) }
            phone.ensureSink(app)
            music.connection.connect()
        }
    }

    override fun execute(name: String, params: JSONObject): JSONObject? = music.commands.execute(name, params)
    override fun showPlayer(ms: Long?): Boolean = music.commands.showPlayer(ms)
    override fun hidePlayer() = music.asked.hidePlayer()
    override fun togglePlay() = music.orders.togglePlay()
    override fun next() = music.orders.next()
    override fun previous() = music.orders.previous()
    override fun pauseForPhone(): Boolean = music.orders.pauseForPhone()
    override fun resumeAfterPhone() = music.orders.resumeAfterPhone()

    fun renewLinkNow() = music.renewal.now()

    /** Shows a made-up track for an adb UI preview, or with null ends it ([PhoneMusic.previewForUi]). */
    fun previewForUi(samples: PreviewSamples?) = music.previewForUi(samples)
}
