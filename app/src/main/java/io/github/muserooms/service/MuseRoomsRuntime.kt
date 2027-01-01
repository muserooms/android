package io.github.muserooms.service

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.SystemClock
import android.util.Log
import android.view.Surface
import io.github.muserooms.R
import io.github.muserooms.admin.PreviewLocale
import io.github.muserooms.admin.UiPreview
import io.github.muserooms.ask.CommandPermissions
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.OwnerAsk
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.audio.EarconPlayer
import io.github.muserooms.audio.MicLoan
import io.github.muserooms.audio.MuseVoice
import io.github.muserooms.audio.VoiceOutput
import io.github.muserooms.audio.WakeCallGuard
import io.github.muserooms.base.AppTexts
import io.github.muserooms.base.CallDiagnostics
import io.github.muserooms.base.EndReason
import io.github.muserooms.base.PreviewSamples
import io.github.muserooms.base.RightClock
import io.github.muserooms.base.installedAt
import io.github.muserooms.base.matchesPairing
import io.github.muserooms.base.oneRound
import io.github.muserooms.browser.SpaceControls
import io.github.muserooms.command.DeviceCommandHandler
import io.github.muserooms.command.DeviceGuide
import io.github.muserooms.command.FeatureHome
import io.github.muserooms.command.Features
import io.github.muserooms.command.MuseCommands
import io.github.muserooms.command.OwnerData
import io.github.muserooms.device.DeviceProfile
import io.github.muserooms.link.AvatarRounds
import io.github.muserooms.link.BlePairingRadio
import io.github.muserooms.link.ChatFile
import io.github.muserooms.link.EndCallSender
import io.github.muserooms.link.LinkCoordinator
import io.github.muserooms.link.MuseLink
import io.github.muserooms.link.NetworkReturn
import io.github.muserooms.link.Pairing
import io.github.muserooms.link.SavedOwner
import io.github.muserooms.muse.audio.SoundPlayer
import io.github.muserooms.muse.protocol.AndroidKeystoreSealer
import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.muse.protocol.DeviceDescription
import io.github.muserooms.muse.protocol.GadgetService
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.muse.protocol.ServiceEvent
import io.github.muserooms.muse.protocol.ServicePolicy
import io.github.muserooms.muse.protocol.WaitReason
import io.github.muserooms.muse.rtc.VideoCall
import io.github.muserooms.muse.wakeword.PreRollFrameBuffer
import io.github.muserooms.muse.wakeword.WakeSensitivity
import io.github.muserooms.music.bluetooth.BluetoothMusic
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.notice.scheduled.NoticeControls
import io.github.muserooms.notice.scheduled.NoticeSender
import io.github.muserooms.notice.scheduled.ScheduledNotice
import io.github.muserooms.phone.AskedPhone
import io.github.muserooms.phone.EchoPhone
import io.github.muserooms.phone.OwnerPhone
import io.github.muserooms.phone.PhoneNearby
import io.github.muserooms.phone.nearby.BondedPhone
import io.github.muserooms.room.PinnedNotes
import io.github.muserooms.room.RoomControls
import io.github.muserooms.room.ScreenRest
import io.github.muserooms.screen.readScreenGeometry
import io.github.muserooms.sensor.Sensors
import io.github.muserooms.state.CallFailure
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.ChatAction
import io.github.muserooms.state.ChatTargets
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.PhoneCalls
import io.github.muserooms.state.USER_LINE
import io.github.muserooms.state.partPictures
import io.github.muserooms.talk.ActiveCall
import io.github.muserooms.talk.AndroidCallDevice
import io.github.muserooms.talk.CallFailures
import io.github.muserooms.talk.CallRequest
import io.github.muserooms.talk.CallTalk
import io.github.muserooms.talk.Conversation
import io.github.muserooms.talk.FreshSessions
import io.github.muserooms.talk.LiveVideo
import io.github.muserooms.talk.MuseRing
import io.github.muserooms.talk.MuseSound
import io.github.muserooms.talk.MuseSpeech
import io.github.muserooms.talk.MusicUnderTalk
import io.github.muserooms.talk.QuickRequests
import io.github.muserooms.talk.VmSessions
import io.github.muserooms.talk.chat.ChatByWords
import io.github.muserooms.talk.chat.ChatCommands
import io.github.muserooms.talk.chat.ChatController
import io.github.muserooms.talk.chat.ChatMove
import io.github.muserooms.talk.chat.ChatMoveRoom
import io.github.muserooms.talk.pictures.conversationPictures
import io.github.muserooms.talk.quick.MusicOnce
import io.github.muserooms.talk.quick.QuickActions
import io.github.muserooms.update.AppUpdater
import io.github.muserooms.update.UpdateMoment
import io.github.muserooms.update.UpdateNews
import io.github.muserooms.voice.VoiceEnrollment
import io.github.muserooms.wake.AudioCaptureLoop
import io.github.muserooms.wake.Hearing
import io.github.muserooms.wake.MicOpener
import io.github.muserooms.wake.MicSharing
import io.github.muserooms.wake.VoiceRecorder
import io.github.muserooms.wake.VoiceTaking
import io.github.muserooms.wake.WakeSettings
import io.github.muserooms.wake.WakeWordSetup
import io.github.muserooms.wake.WakeWords
import io.github.muserooms.widget.WidgetControls
import io.github.muserooms.words.SpokenWords
import java.io.File
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONObject

@SuppressLint("StaticFieldLeak")
object MuseRoomsRuntime {
    private const val TAG = "MuseRooms"
    private val runtimeExceptionHandler = CoroutineExceptionHandler { _, throwable ->
        Log.e(TAG, "Unhandled background coroutine exception", throwable)
    }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + runtimeExceptionHandler)
    private val _state = MutableStateFlow(MuseRoomsUiState())
    /** Pinged by the mic loop after each frame; a call's input waits on it. */
    private val frameReady = kotlinx.coroutines.channels.Channel<Unit>(kotlinx.coroutines.channels.Channel.CONFLATED)
    val state: StateFlow<MuseRoomsUiState> = _state.asStateFlow()
    internal val commandPermissions = CommandPermissions()

    private var appContext: Context? = null

    private fun mainChatNames(): Set<String> =
        setOfNotNull(appContext?.getString(R.string.chat_main), appContext?.getString(R.string.chat_main_full))

    private var store: GadgetStateStore? = null
    private var storeDir: File? = null

    internal val volume = CallVolume({ appContext })
    internal val music = BluetoothMusic({ appContext }, volume)
    internal val scheduled = NoticeControls()
    internal val quickActions = QuickActions()
    internal val pages = SpaceControls()
    internal val scene = RoomControls()
    internal val readGate = MuseReadGate()
    internal val ownerAsk = OwnerAsk()
    internal val nearby = PhoneNearby { askedPhone }
    internal val sensors = Sensors({ appContext }, scope, nearby::seen) { _state.value.resting }
    internal val widgets = WidgetControls({ _state.value.callPhase != CallPhase.IDLE }, music)
    internal val phoneNotices = PhoneNotices({ appContext }, ::museLines)
    private val earcons = EarconPlayer(volume::chimeVolume)
    private val museVoice = MuseVoice(volume)
    internal val voiceRecorder = VoiceRecorder({ appContext }, earcons)
    internal val wakeWords = WakeWords({ appContext })
    private val sound = MuseSound({ isCallActive }, museVoice, { voiceRecorder.enrollment.active }) { appContext }
    internal var soundPlayerFactory: () -> SoundPlayer by sound::newPlayer
    internal val runtimeSoundPlayer: SoundPlayer get() = sound.player
    internal fun closeSoundPlayer() = sound.close()

    /** The answer button on Muse's call: a conversation where Muse speaks first. */
    fun answerMuseCall() = ring.accept()
    /** The decline button on Muse's call. */
    fun declineMuseCall() = ring.decline()

    private val calls = ActiveCall()
    private val texts = AppTexts { appContext }
    private val notes = PinnedNotes { appContext?.getSharedPreferences("pinned_notice", Context.MODE_PRIVATE) }
    /** What the features may use of all this. */
    private val featureHome = object : FeatureHome {
        override val volume get() = this@MuseRoomsRuntime.volume
        override val notices get() = phoneNotices
        override val widgets get() = this@MuseRoomsRuntime.widgets
        override val scheduled get() = this@MuseRoomsRuntime.scheduled
        override val quickActions get() = this@MuseRoomsRuntime.quickActions
        override val pages get() = this@MuseRoomsRuntime.pages
        override val scene get() = this@MuseRoomsRuntime.scene
        override val readGate get() = this@MuseRoomsRuntime.readGate
        override val nearby get() = this@MuseRoomsRuntime.nearby
        override val sensors get() = this@MuseRoomsRuntime.sensors
        override val phone get() = askedPhone
        override val wakeWord get() = wakeWordSetup
        override suspend fun sendRecording(session: LinkSession, number: Int) = this@MuseRoomsRuntime.phone.recordings.send(readGate, session, number)
        override fun deleteOwnWakeWord() = wake.deleteOwn()
        override fun ran(name: String) = quick.museRan(name)
    }
    private val features = Features.of(featureHome)
    private val ownerData = OwnerData(_state, notes, features.all)
    private val musicUnderTalk = MusicUnderTalk(_state, volume, music.state)
    private val speech: MuseSpeech = MuseSpeech(_state, sound, museVoice, musicUnderTalk, { appContext }, { isCallActive }, { phone.calls.ownerOnPhone })

    private val links = LinkCoordinator(
        scope, { store }, { _state.value.linkConnected }, { isCallActive },
        { network.isOnline() }, ::buildDeviceDescription,
    )

    private val video = LiveVideo(_state) { isCallActive }
    private val preRollBuffer = PreRollFrameBuffer()
    private val wakeCalls = WakeCallGuard()
    private val callDevice = AndroidCallDevice(earcons, volume) { appContext }

    private val endCalls: EndCallSender = EndCallSender(scope, _state, { store }, { link.control }, wakeCalls, texts, { link.reconnect() })

    internal val link: MuseLink = MuseLink(scope, _state, this, { store }, { storeDir }, links, endCalls, texts, linkRoom())
    private val network: NetworkReturn = NetworkReturn(scope, _state, { appContext }, link)
    private val avatars = AvatarRounds(scope, _state, this, { store }, { storeDir }, { appContext != null }, link)
    private val notices = NoticeSender(scope, scheduled, _state, { store }, link, RightClock({ appContext?.installedAt() ?: 0L }))
    private val updateNews = UpdateNews(scope, scheduled) { appContext }
    private val rest = ScreenRest(_state, wakeCalls)
    private val voiceTaking = VoiceTaking(_state, { isCallActive }, rest, voiceRecorder.enrollment, museVoice)

    private val musicOnce = MusicOnce()
    private val quick: QuickRequests = QuickRequests(scope, quickActions, _state, calls, { call -> hangupCall(EndReason.QUICK_ACTION, expectedCall = call) }, { appContext }, ::runQuickCommand, musicOnce, music.state, widgets.widgets)

    private val conversation: Conversation = Conversation(scope, _state, calls, { store }, conversationRoom(), callDevice, preRollBuffer, wakeCalls,
        quick, endCalls, texts, { video.decoder.resetSession() }, ::callTalk)

    private val ring: MuseRing = MuseRing(scope, _state, calls, ringRoom())

    private fun linkRoom(): MuseLink.Room = object : MuseLink.Room {
        override val inCall get() = isCallActive
        override val started get() = appContext != null
        override fun newService(store: GadgetStateStore, onEvent: (ServiceEvent) -> Unit) = gadgetService(store, onEvent)
        override fun closeSoundPlayer() = this@MuseRoomsRuntime.closeSoundPlayer()
        override fun clearWifiWarning() = network.clearWarning()
        override fun serviceWaits(reason: WaitReason) = network.serviceWaits(reason)
        override fun mainChatNames() = this@MuseRoomsRuntime.mainChatNames()
        override fun savedPinned(ownerKey: String) = notes.saved(ownerKey)
        override fun connected(session: LinkSession, ownerKey: String) { avatars.fetch(); updateNews.tell(session, ownerKey) }
        override fun unpaired(hangupReason: EndReason, message: String) = pairing.unpaired(hangupReason, message)
    }

    /** As the official clients do it; only without a network the service waits instead of trying. */
    internal val linkPolicy by lazy { ServicePolicy(isNetworkAvailable = network::isOnline) }

    /** The SDK's connection service with this app's commands. */
    private fun gadgetService(st: GadgetStateStore, onEvent: (ServiceEvent) -> Unit) = GadgetService(
        st,
        // The service fills in each pairing's node id.
        buildDeviceDescription(nodeId = ""),
        commands = { owner -> commands.build(this, owner.pairingId, sound.player) },
        onEvent = onEvent,
        policy = linkPolicy,
        onCommandEvent = CallDiagnostics::record,
        // Crash reports stay off: none are recorded or sent unless the owner opts in.
    )

    private fun conversationRoom(): Conversation.Room = object : Conversation.Room {
        override fun ownerOnPhone() = phone.calls.ownerOnPhone
        override fun phoneAway() = phone.chosen.blocksTalk
        override fun refused() { _talkRefused.tryEmit(Unit) }
        override fun retryLink() = link.retryNow()
        override fun silence() { speech.stop(); sound.close() }
        override fun endRing() = ring.takenByOwner()
        override fun failed(request: CallRequest, failure: CallFailure) = failures.failed(request, failure)
        override fun prepareNext(delayMs: Long) = resumeAfterCall(delayMs)
    }

    private fun ringRoom(): MuseRing.Room = object : MuseRing.Room {
        override fun voicePlaying() = museVoice.playing
        override fun recordingVoice() = voiceRecorder.enrollment.active
        override fun ownerOnPhone() = phone.calls.ownerOnPhone
        override fun phoneAway() = phone.chosen.blocksTalk
        override fun startTalk(greeting: Boolean, answering: Boolean) = startVoiceCall(greeting = greeting, answering = answering)
        override fun hangUp(reason: EndReason, expectedCall: Long?, chime: Boolean) = hangupCall(reason, expectedCall, chime)
        override fun stopVoice() = speech.stop()
    }

    private fun callWords(): CallTalk.Words = object : CallTalk.Words {
        override fun endPhoneCall(said: String, callGen: Long) = phone.calls.endsCall(said, callGen)
        override fun changeChat(said: String) = chatByWords.take(said)
        override fun answerMuse(yes: Boolean?, callGen: Long) = ring.answered(yes, callGen)
        override fun hangUp(reason: EndReason) = hangupCall(reason)
        override fun answerQuestion(said: String) = ownerAsk.answerByVoice(said)
        override fun messageShown() = phoneNotices.dropShownInConversation()
    }

    private fun callTalk(request: CallRequest): Conversation.Talk = CallTalk(
        request, scope, _state, calls, links, { link.control }, endCalls, quick, callDevice, preRollBuffer, frameReady, callWords(), conversationPictures,
        newSessions = ::vmSessions, newCall = { it.open(video.decoder) }, resetVideo = { video.decoder.resetSession() },
    )

    private fun vmSessions(request: CallRequest): FreshSessions = VmSessions(
        request, _state, calls, links, { link.control }, texts, network::isOnline,
        refreshToken = { link.rotateToken(it).first }, retryLink = link::retryNow,
    )

    private val micLoan = MicLoan()
    private val phone: OwnerPhone = OwnerPhone(scope, _state, { appContext }, ::callPrefs, micLoan, volume, phoneNotices, music, phoneRoom())

    /** What Muse said and wrote in the conversation that is open now; null with none open. */
    private fun museLines(): List<String>? = _state.value.takeIf { it.callPhase != CallPhase.IDLE }
        ?.transcriptText?.split("\n\n")?.filter { !it.startsWith(USER_LINE) }?.map { partPictures(it).first }?.filter { it.isNotBlank() }

    private fun phoneRoom(): OwnerPhone.Room = object : OwnerPhone.Room {
        override val inTalk get() = isCallActive
        override fun startTalk() = startVoiceCall(wakeGeneration = wakeCalls.generation, inPhoneCall = true)
        override fun stopRecordingVoice() = voiceRecorder.enrollment.end()
        override fun openWakeWord() = wakeWords.open(_state.value.wakeSensitivity)
        override fun hangUp(reason: EndReason, expectedCall: Long?) = hangupCall(reason, expectedCall)
        override fun stopVoice() = speech.stop()
    }

    @Volatile private var micSharing: MicSharing? = null
    private val capture = AudioCaptureLoop(micLoan, scope, _state, preRollBuffer, wakeCalls,
        MicOpener(DeviceProfile.current.mic)::open, wakeWords::openOrDeaf, object : Hearing.Room {
        override val word get() = wakeWords.state.value
        private var repair: Job? = null
        override val callActive get() = isCallActive
        override val block get() = when {
            calls.closingHolds() -> "call_closing"
            endCalls.paused -> "end_unconfirmed"
            voiceRecorder.enrollment.active -> "voice_recording"
            else -> null
        }
        override fun micTaken() = micSharing?.taken() == true
        override fun micCameBack() = micSharing?.cameBack() == true
        override fun woke(generation: Long) {
            if (!startVoiceCall(wakeGeneration = generation)) {
                Log.i(TAG, "Wake word heard, no call started")
                CallDiagnostics.note("wake heard, no call")
            }
        }
        override fun wokeAlone() {
            preRollBuffer.muteUntil(SystemClock.elapsedRealtime() + callDevice.startSoundMs())
            earcons.playWakeChime()
        }
        override fun frameForCall() { frameReady.trySend(Unit) }
        override fun overflow() {
            hangupCall(EndReason.INPUT_OVERFLOW)
            failures.neverOpened()
        }
        override fun heard(pcm: ByteArray?) { if (pcm == null) voiceRecorder.enrollment.endedIdle() else voiceRecorder.enrollment.hear(pcm) }
        override fun repairWord() { if (repair?.isActive != true) repair = scope.launch(Dispatchers.IO) { wakeWords.repair() } }
    })

    internal val updater = AppUpdater({ appContext }, scope, ::updateBusy)

    private fun updateBusy(): Boolean = UpdateMoment.mustWait(
        _state.value, isCallActive, callSoundHere = echoPhone?.talking == true, voiceRecording = voiceRecorder.enrollment.active)

    /** Installs a newer release now (Update in the settings); it waits for its [UpdateMoment]. */
    suspend fun updateApp(): String = updater.update()

    /** The same for a press on the screen or for Muse: the screen says when it did not work. */
    fun updateAppAsync() { scope.launch { updater.updateAsked() } }

    private val isCallActive: Boolean
        get() = calls.active

    /** When the app starts; again when its service or its screen does, for what may have changed since. */
    fun initialize(context: Context) {
        val ctx = context.applicationContext
        val ownerLeft = synchronized(this) { appContext == null && startOnce(ctx) }
        refreshStateFromDisk()
        restoreSettings(ctx)
        startPhone(ctx)
        music.start()
        sensors.start()
        // Killed in the middle of it: the last owner's data goes now, once the features know where theirs is.
        if (ownerLeft) scope.launch { ownerData.forget(ctx) }
        ensureBackgroundLoops()
    }

    /** True when the app was killed before it had forgotten the last owner. */
    private fun startOnce(ctx: Context): Boolean {
        val ownerLeft = ownerData.unfinished(ctx)
        // A debug build may show another language for screenshots (ACTION_PREVIEW_LOCALE).
        appContext = PreviewLocale.wrap(ctx)
        // Before anything tells Muse about the screen: the briefs and guides use its size.
        readScreenGeometry(ctx)
        earcons.loadClips(ctx)
        SpokenWords.ownWakeWord = { wakeWords.state.value.own }
        features.load(ctx)
        updater.start()
        prepareSound(ctx)
        network.watch(ctx)
        followConversation(ctx)
        openStore(ctx)
        return ownerLeft
    }

    private fun prepareSound(ctx: Context) {
        VoiceOutput.choose(ctx)
        volume.recover()
        volume.makeRoom()
        volume.syncVoice()
    }

    private fun followConversation(ctx: Context) {
        scope.launch {
            _state.collect {
                oneRound(TAG, "following the conversation") {
                    rest.follow(it)
                    musicUnderTalk.follow(it)
                    // A Wi-Fi kick held back by a call runs once the call is over.
                    if (network.kickPending && it.callPhase == CallPhase.IDLE) network.tryKick()
                }
            }
        }
        scope.launch { musicUnderTalk.followMusic() }
    }

    /** The pairing and the tokens. */
    private fun openStore(ctx: Context) {
        val dir = File(ctx.filesDir, "musegadget")
        storeDir = dir
        // Secrets sealed before the app was renamed move to the new key first.
        SecretKeyMove.run(dir)
        store = GadgetStateStore(
            dir,
            // What Muse made for this owner goes when the pairing does, so the next owner never sees it.
            ownerData = features.ownerFiles(ctx.filesDir),
            // The SDK token and the device's tokens stay encrypted on disk, with a key kept in Android Keystore.
            sealer = AndroidKeystoreSealer(SecretKeyMove.ALIAS),
            onOwnerGone = {
                ownerData.begin(ctx)
                scope.launch { ownerData.forget(ctx) }
            },
        )
    }

    private fun restoreSettings(ctx: Context) {
        callPrefs()?.let { p -> _state.update { it.copy(silenceLength = p.getInt("silence_length", 1), videoCallEnabled = p.getBoolean("video", false)) } }
        wakeWords.start()
        wake.restore()
    }

    private fun startPhone(ctx: Context) {
        if (phone.started) return
        micSharing = MicSharing(ctx)
        phone.start(ctx)
    }

    internal fun onConfigurationChanged() {
        refreshStateFromDisk()
        if (wakeWords.outdated && !isCallActive) capture.restartAudioLoop()
    }

    fun refreshPermissions() {
        val ctx = appContext ?: return
        val hasMic = ctx.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        _state.update { it.copy(hasMicPermission = hasMic) }
        if (hasMic) {
            capture.ensureAudioLoop()
        }
    }

    fun attachVideoSurface(surface: Surface?) {
        video.decoder.attachSurface(surface)
        if (surface != null) {
            (calls.session as? VideoCall)?.requestKeyframe()
        }
    }

    fun toggleVideoCallMode() {
        val on = !_state.value.videoCallEnabled
        callPrefs()?.edit()?.putBoolean("video", on)?.apply()
        _state.update { it.copy(videoCallEnabled = on) }
    }

    internal fun attachStoreForTest(
        testStore: GadgetStateStore?,
        testStoreDir: File? = null,
        initialState: MuseRoomsUiState? = null,
    ) {
        closeSoundPlayer()
        link.stopService()
        avatars.forget()
        links.clearPrewarmedVoiceLink(clearVmCache = true)
        endCalls.clear()
        link.forget()
        calls.forgetOwner()
        store = testStore
        storeDir = testStoreDir
        if (initialState != null) {
            _state.value = initialState
        }
    }

    private val savedOwner = SavedOwner(_state, { store }, { storeDir }, texts, notes, ::micAllowed, { link.isLive(it) }, ::mainChatNames)

    fun refreshStateFromDisk() = savedOwner.show()

    private fun micAllowed(): Boolean? = appContext?.let {
        it.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }

    private val pairing: Pairing = Pairing(
        scope, _state, { store }, { storeDir ?: appContext?.let { File(it.filesDir, "musegadget") } },
        link, links, endCalls, avatars, savedOwner, texts,
        object : Pairing.Room {
            override val talkingOwner get() = if (calls.active) calls.ownerKey else null
            override fun closeSoundPlayer() = sound.close()
            override fun hangUp(reason: EndReason) = hangupCall(reason)
        },
        BlePairingRadio({ appContext }, { store }),
    )

    internal fun tokenChangesOwner(pairedHint: String, newToken: String) = pairing.tokenChangesOwner(pairedHint, newToken)
    fun setSdkToken(rawToken: String): Result<Unit> = pairing.setToken(rawToken)
    fun openSetupStep(step: Int?) = pairing.openSetupStep(step)
    fun startBlePairing(timeoutSec: Int = 600, force: Boolean = false) = pairing.window.open(timeoutSec, force)
    fun stopBlePairing() = pairing.window.stop()

    private fun callPrefs() = appContext?.getSharedPreferences("call", Context.MODE_PRIVATE)

    fun setSilenceLength(length: Int) {
        val v = length.coerceIn(0, 2)
        callPrefs()?.edit()?.putInt("silence_length", v)?.apply()
        _state.update { it.copy(silenceLength = v) }
    }

    /** A call was refused because the device the owner set is not connected; the screen flashes red. */
    private val _talkRefused = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val talkRefused: kotlinx.coroutines.flow.SharedFlow<Unit> = _talkRefused

    /** False while anything else has the microphone. */
    internal fun recordVoice(person: String, phrases: List<String>, count: Int): Boolean = voiceTaking.begin(person, phrases, count)
    /** For the setup of the owner's own wake word. */
    internal val wakeWordSetup = WakeWordSetup(voiceRecorder, wakeWords, object : WakeWordSetup.Room {
        override val readyToRecord get() = voiceTaking.possible
        override fun record(lines: List<VoiceEnrollment.Line>) = voiceTaking.begin(lines)
        override suspend fun sendToChat(text: String, mime: String, name: String, bytes: ByteArray) {
            val session = link.control?.session ?: throw java.io.IOException("not connected to Muse")
            // Without the list of chats the main one is not the owner's choice.
            val chats = _state.value.chats ?: throw java.io.IOException("the chosen chat cannot be read")
            ChatFile.send(session, chats.threadId, text, mime, name, bytes)
        }
        override fun use(word: ByteArray) = wake.replaceOwn(word)
    })

    /** Phone calls on the Echo Show itself, or null where it cannot carry their sound. */
    internal val echoPhone: EchoPhone? get() = phone.echo
    /** By the wake word, or the button on the call card. */
    fun talkInPhoneCall() = phone.calls.talkInCall()
    fun setRecordCalls(on: Boolean) = phone.recordings.setAll(on)
    /** The owner's phone, for what Muse asks of it. */
    internal val askedPhone: AskedPhone get() = phone
    internal fun onPhoneCalls(calls: PhoneCalls) = phone.onNoticedCalls(calls)
    internal fun onPhoneConnection(address: String?, connected: Boolean) = phone.chosen.onConnection(address, connected)
    fun ancsDump(): List<String> = phone.dump()
    fun bondedPhones(): List<BondedPhone> = phone.bonded()
    fun setPhoneRequired(on: Boolean) = phone.chosen.setRequired(on)
    fun setPhoneAutoConnect(on: Boolean) = phone.chosen.setAutoConnect(on)
    fun canReachPhone(): Boolean = phone.canReach()
    fun setPhone(phone: BondedPhone?) = this.phone.chosen.choose(phone)

    private val wake = WakeSettings(_state, ::callPrefs, wakeWords) { capture.restartAudioLoop() }
    internal fun savedSensitivity(name: String?): WakeSensitivity = WakeSettings.savedSensitivity(name)
    fun setWakeSensitivity(next: WakeSensitivity) = wake.setSensitivity(next)
    internal fun useOwnWakeWord(own: Boolean): Boolean = wake.useOwn(own)
    internal fun deleteOwnWakeWord() = wake.deleteOwn()

    internal fun pendingEndCallsFor(ownerKey: String, vmId: String) = endCalls.snapshot(ownerKey, vmId)
    internal fun enqueuePendingEndCall(ownerKey: String, vmId: String, callId: String, bodyBytes: ByteArray, autoFlush: Boolean = true) =
        endCalls.enqueue(ownerKey, vmId, callId, bodyBytes, autoFlush)

    private val preview = UiPreview(scope, _state, texts, notes, { appContext }, object : UiPreview.Room {
        override fun showMusic(samples: PreviewSamples?) = music.previewForUi(samples)
        override val phoneConnected get() = phone.chosen.connected
        override fun hangUp(reason: EndReason) = hangupCall(reason)
        override fun showSaved() = refreshStateFromDisk()
    })
    fun applyUiPreview(mode: String) = preview.show(mode)

    /** Starts a conversation with Muse, see [Conversation.start]; false when none can start now. */
    fun startVoiceCall(threadId: String? = null, wakeGeneration: Long? = null, greeting: Boolean = false, answering: Boolean = false, inPhoneCall: Boolean = false): Boolean =
        conversation.start(threadId, wakeGeneration, greeting, answering, inPhoneCall)

    fun bargeInCall() = conversation.bargeIn()

    internal fun hangupCall(reason: EndReason = EndReason.USER_HANGUP, expectedCall: Long? = null, chime: Boolean = true): Unit =
        conversation.hangUp(reason, expectedCall, chime)

    private fun resumeAfterCall(delayMs: Long) {
        if (_state.value.isPaired && _state.value.linkConnected) {
            links.ensurePrewarmedVoiceLink(delayMs = delayMs)
            avatars.fetch(delayMs = 1_500L)
        }
    }

    private fun ensureBackgroundLoops() {
        link.ensureService()
        avatars.ensureLoop()
        notices.ensureLoop()
        phone.chosen.ensureReachLoop()
        if (_state.value.hasMicPermission) {
            capture.ensureAudioLoop()
        }
    }

    internal fun sendNoticeNow(n: ScheduledNotice) = notices.sendNow(n)
    fun setResting(on: Boolean, listens: Boolean = false) = rest.set(on, listens)
    fun reconnectNow() = link.reconnectNow()

    internal fun buildDeviceDescription(nodeId: String): DeviceDescription =
        DeviceGuide.description(nodeId, texts.get(R.string.chat_first_message, ChatTargets.FIRST_MESSAGE))

    private val chat = ChatController(
        _state, { store?.matchesPairing(it) == true }, { link.control?.session },
        { storeDir }, ::mainChatNames, texts::get,
    )

    internal suspend fun changeChat(
        owner: String,
        name: String,
        action: ChatAction,
        session: LinkSession? = link.control?.session,
    ): ChatTargets = chat.changeChat(owner, name, action, session)

    internal suspend fun dropGoneChats() = chat.dropGone()
    private val failures: CallFailures = CallFailures(scope, _state, { isCallActive }, endCalls, chat::dropGone)
    fun closeCallFailure() = failures.close()
    private val chatMove = ChatMove(scope, _state, ChatMoveRoom(calls, links, conversation))
    private val chatByWords = ChatByWords(scope, _state, chat, chatMove, ::mainChatNames)

    private val deviceCommands = DeviceCommandHandler(_state, { store }, { appContext }, sound::close, musicOnce, music, volume, notes::save)

    private val commands: MuseCommands = MuseCommands({ store }, { appContext }, commandPermissions, ChatCommands(_state, chat, texts, chatMove), deviceCommands, commandsRoom(), featureHome, features)

    private fun commandsRoom(): MuseCommands.Room = object : MuseCommands.Room {
        override suspend fun speak(session: LinkSession, path: String, onlyIf: (() -> Boolean)?) = speech.speak(session, path, onlyIf)
        override suspend fun ring(topic: String, speak: suspend (onlyIf: () -> Boolean) -> Unit) = ring.call(topic, speak)
        override val updater get() = this@MuseRoomsRuntime.updater
        override fun updateApp() = updateAppAsync()
    }

    internal fun buildDeviceCommands(session: LinkSession, ownerKey: String, player: SoundPlayer): List<Command> =
        commands.build(session, ownerKey, player)

    /** One the device runs itself, for a quick action. */
    private fun runQuickCommand(name: String, params: JSONObject, ownerKey: String) { deviceCommands.executeDeviceCommand(name, params, ownerKey, quick = true) }

    internal fun executeDeviceCommand(
        name: String,
        params: JSONObject,
        ownerKey: String? = null,
    ): JSONObject = deviceCommands.executeDeviceCommand(name, params, ownerKey)
}

