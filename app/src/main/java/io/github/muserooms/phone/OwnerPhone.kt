package io.github.muserooms.phone

import android.content.Context
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.audio.MicLoan
import io.github.muserooms.audio.PhoneQuiet
import io.github.muserooms.base.CallDiagnostics
import io.github.muserooms.base.EndReason
import io.github.muserooms.base.HandlerSteps
import io.github.muserooms.music.MusicPlayer
import io.github.muserooms.notice.NoticeSource
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.notice.iphone.AncsClient
import io.github.muserooms.notice.iphone.iPhoneNoticeId
import io.github.muserooms.notice.iphone.toNotice
import io.github.muserooms.phone.calls.PhoneCallList
import io.github.muserooms.phone.calls.toEntry
import io.github.muserooms.phone.nearby.BondedPhone
import io.github.muserooms.phone.nearby.ChosenPhone
import io.github.muserooms.phone.nearby.LeRadio
import io.github.muserooms.phone.nearby.PhoneSignal
import io.github.muserooms.phone.nearby.PhoneWatcher
import io.github.muserooms.phone.recording.PhoneRecordings
import io.github.muserooms.phone.sound.CallEar
import io.github.muserooms.phone.sound.OwnerWakeEar
import io.github.muserooms.phone.sound.PhoneQuietSpeaker
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.PhoneCalls
import io.github.muserooms.voice.WakeEar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * All of the owner's phone: which one it is ([chosen]), its calls ([calls]) and their recordings ([recordings]), with the
 * parts of the device they run on, which are made when the app starts ([start]). The rest of the app is in [Room].
 */
internal class OwnerPhone(
    scope: CoroutineScope,
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    private val context: () -> Context?,
    /** The device's own settings for calls. */
    private val prefs: () -> SharedPreferences?,
    private val mic: MicLoan,
    private val volume: CallVolume,
    /** What the phone notifies of. */
    private val notices: PhoneNotices,
    private val music: MusicPlayer,
    private val room: Room,
) : AskedPhone {
    /** The conversation with Muse, as the phone needs it. */
    interface Room {
        val inTalk: Boolean
        /** Starts one inside a phone call. */
        fun startTalk(): Boolean
        /** Opens what hears the wake word in a phone call; throws when it cannot run. */
        fun openWakeWord(): WakeEar
        /** The owner does not say their wake word for the training any more. */
        fun stopRecordingVoice()
        fun hangUp(reason: EndReason, expectedCall: Long? = null)
        /** Stops Muse's recorded voice. */
        fun stopVoice()
    }

    private var watcher: PhoneWatcher? = null
    /** Reads the set iPhone's ringing calls and notifications over Bluetooth (Apple's notification service). */
    private var ancs: AncsClient? = null
    private var signal: PhoneSignal? = null
    /** The music stays off while the owner is on the phone. */
    private var quiet: PhoneQuiet? = null
    @Volatile override var echo: EchoPhone? = null
        private set

    val calls = OwnerCalls(scope, _state, { echo?.let(::EchoLine) }, object : OwnerCalls.Room {
        override val inTalk get() = room.inTalk
        override fun startTalk() = room.startTalk()
        override fun stopRecordingVoice() = room.stopRecordingVoice()
        override fun hangUp(reason: EndReason, expectedCall: Long?) = room.hangUp(reason, expectedCall)
        override fun stopVoice() = room.stopVoice()
        override fun ringing(on: Boolean) = notices.setRinging(on)
        override fun quiet(busy: Boolean) { this@OwnerPhone.quiet?.follow(busy) }
    })
    override val callOut = CallOut(scope)
    val recordings = PhoneRecordings(scope, _state, prefs, context, { echo != null }, lost = { echo?.recording = false })
    val chosen = ChosenPhone(scope, _state, prefs, radio(), followers())

    /** Puts the calls on the screen too, once the app has a context. */
    private var onNoticed: (PhoneCalls) -> Unit = calls::follow

    val started: Boolean get() = watcher != null

    fun start(ctx: Context) {
        watcher = PhoneWatcher(ctx, onEvent = chosen::onConnection).also { it.start() }
        notices.start()
        val main = Handler(Looper.getMainLooper())
        val later: (Long, () -> Unit) -> Unit = { ms, step -> main.postDelayed(step, ms) }
        val sources = CallSources(_state, SystemClock::elapsedRealtime, System::currentTimeMillis, later,
            { echo?.recording == true }, { notices.keep(it.toEntry()) }, callOut::begun, calls::follow)
        onNoticed = { calls -> main.post { sources.noticed(calls) } }
        echo = EchoPhone.install(ctx, volume, mic, { chosen.address }, ::openEar, { _state.value.recordCalls }, recordings::openTape) { now, muted ->
            main.post { sources.line(now, muted) }
        }
        // Also when calls are not taken here any more: what was recorded before must go in time.
        recordings.keepClearing()
        quiet = prefs()?.let { prefs -> PhoneQuiet(PhoneQuietSpeaker(volume, prefs, ctx.getSystemService(AudioManager::class.java), music), later).also { it.recover() } }
        signal = PhoneSignal(LeRadio(ctx), HandlerSteps { main },
            busy = { echo?.line?.inCall == true || music.state.value.playing },
            onLink = { ancs?.onLeLink() })
        ancs = AncsClient(ctx, PhoneCallList(::tellNoticed), { notices.add(it.toNotice()) }, { notices.remove(iPhoneNoticeId(it)) }, { n -> main.post { sources.seen(n) } },
            wantsNews = notices::wanted, leUp = { signal?.up == true }, onShared = notices::markShared)
        chosen.restore()
        recordings.restore()
    }

    /** The iPhone's notifications tell of its calls. */
    fun onNoticedCalls(calls: PhoneCalls) = onNoticed(calls)

    private fun tellNoticed(calls: PhoneCalls) {
        ancs?.note(calls.forLog)
        onNoticedCalls(calls)
    }

    private fun openEar(): CallEar =
        OwnerWakeEar({ room.openWakeWord() }, onWake = {
            CallDiagnostics.note("wake heard in a phone call")
            calls.talkInCall()
        }) { Log.i("MuseRoomsCall", it) }

    /** Devices bonded to the Echo Show, for the "talk only while this phone is connected" choice. */
    fun bonded(): List<BondedPhone> = watcher?.bonded().orEmpty()

    /** Android lets only a privileged app ask a device to connect. */
    fun canReach(): Boolean = context()?.checkSelfPermission("android.permission.BLUETOOTH_PRIVILEGED") == PackageManager.PERMISSION_GRANTED

    override val address get() = chosen.address
    override val connected get() = chosen.connected
    override val recordsCalls get() = _state.value.recordCalls
    override fun recordCalls(on: Boolean) = recordings.setAll(on)
    override val recorded get() = recordings.kept
    override suspend fun readSignal(): Int? = signal?.read()
    override suspend fun reach() { signal?.reach() }
    override fun outProblem(): String? = calls.outProblem()
    override fun place(digits: String) = calls.place(digits)

    /** The iPhone notice link's state and its last events, for dumpsys. */
    fun dump(): List<String> = ancs?.dump().orEmpty() + listOfNotNull(signal?.dump())

    private fun radio() = object : ChosenPhone.Radio {
        override fun isConnected(address: String) = watcher?.isConnected(address) == true
        override fun connect(address: String) = watcher?.connect(address) == true
        override val mayConnect get() = canReach()
    }

    private fun followers() = object : ChosenPhone.Room {
        override fun chosenChanged() { echo?.line?.chosenChanged() }
        override fun follow(address: String?, connected: Boolean) {
            ancs?.follow(address, connected)
            signal?.follow(address, connected)
            if (!connected) notices.gone(NoticeSource.IPHONE)
        }
        override fun wentAway() = room.hangUp(EndReason.PHONE_AWAY)
    }

    private class EchoLine(private val phone: EchoPhone) : OwnerCalls.Line {
        override val connected get() = phone.line.connected
        override val talking get() = phone.talking
        override var held by phone::held
        override fun dial(digits: String) = phone.line.dial(digits)
        override fun hangUp() = phone.line.hangUp()
    }
}
