package io.github.muserooms.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.media.AudioManager
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import io.github.muserooms.R
import io.github.muserooms.base.EndReason
import io.github.muserooms.kiosk.Kiosk
import io.github.muserooms.room.RoomCue
import io.github.muserooms.room.SceneKind
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.screen.readScreenGeometry
import io.github.muserooms.service.MuseRoomsRuntime
import io.github.muserooms.service.MuseRoomsService
import io.github.muserooms.service.runtimeControls
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.ErrorSeverity
import io.github.muserooms.state.MuseBusy
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.ScreenStage
import io.github.muserooms.ui.browser.Browser
import io.github.muserooms.ui.call.CallFailureCard
import io.github.muserooms.ui.call.CallOpening
import io.github.muserooms.ui.call.CallScreen
import io.github.muserooms.ui.call.CallWidget
import io.github.muserooms.ui.call.CaptionPictures
import io.github.muserooms.ui.call.CardWindow
import io.github.muserooms.ui.call.RingCard
import io.github.muserooms.ui.call.RingHost
import io.github.muserooms.ui.call.VideoStage
import io.github.muserooms.ui.common.Fades
import io.github.muserooms.ui.common.FullScreen
import io.github.muserooms.ui.common.MUSE_BLUE
import io.github.muserooms.ui.common.PerimeterFrameView
import io.github.muserooms.ui.common.canvasParams
import io.github.muserooms.ui.common.place
import io.github.muserooms.ui.common.scaledParams
import io.github.muserooms.ui.common.talkFlipDue
import io.github.muserooms.ui.full.FullPage
import io.github.muserooms.ui.full.PicturesPage
import io.github.muserooms.ui.full.chatPicture
import io.github.muserooms.ui.glass.CardGlass
import io.github.muserooms.ui.glass.LiveGlass
import io.github.muserooms.ui.input.BackStep
import io.github.muserooms.ui.input.RoomTap
import io.github.muserooms.ui.input.SwipeLook
import io.github.muserooms.ui.input.TalkTap
import io.github.muserooms.ui.input.TopButton
import io.github.muserooms.ui.input.TouchGate
import io.github.muserooms.ui.mark.MARK_MUTED
import io.github.muserooms.ui.mark.MarkArt
import io.github.muserooms.ui.mark.MuseMark
import io.github.muserooms.ui.rest.RestDim
import io.github.muserooms.ui.rest.RestHost
import io.github.muserooms.ui.rest.RestKeeper
import io.github.muserooms.ui.room.RoomView
import io.github.muserooms.ui.room.SceneLoop
import io.github.muserooms.ui.room.StillPicture
import io.github.muserooms.ui.settings.CommandSettings
import io.github.muserooms.ui.settings.OwnerHost
import io.github.muserooms.ui.settings.OwnerScreens
import io.github.muserooms.ui.setup.AppPermissions
import io.github.muserooms.ui.setup.SetupHost
import io.github.muserooms.ui.setup.SetupScreen
import io.github.muserooms.ui.standby.LinkOutage
import io.github.muserooms.ui.standby.StandbyFacts
import io.github.muserooms.ui.standby.StandbyHost
import io.github.muserooms.ui.standby.StandbyNotice
import io.github.muserooms.ui.standby.StandbyScreen
import io.github.muserooms.ui.standby.TalkCard
import io.github.muserooms.ui.standby.blockLocalServiceWorkers
import io.github.muserooms.ui.status.EdgeLight
import io.github.muserooms.ui.status.MIC_BUTTON_X
import io.github.muserooms.ui.status.MIC_HINT_W
import io.github.muserooms.ui.status.MicHint
import io.github.muserooms.ui.status.ResultBanner
import io.github.muserooms.ui.status.VOLUME_HUD_W
import io.github.muserooms.ui.status.VolumeHud
import io.github.muserooms.ui.status.VolumeKeys
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class MainActivity : Activity() {
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var clockJob: Job? = null
    private var resumed = false
    private val fullScreen = FullScreen(this)
    private val commandSettings = CommandSettings(this, uiScope) { banner.show(it) }
    /** What the screen shows of the features, and what it can ask of them. */
    private val app = runtimeControls()

    /**
     * This screen's sizes. Everything but the scene and muse.ai is laid out in design units
     * (960x480 or larger, see [ScreenGeometry]) and scaled to the screen; on a 960x480 screen
     * a design unit is a pixel.
     */
    private lateinit var geo: ScreenGeometry
    private val fades = Fades()

    // The room, and what lies over it.
    private lateinit var rootFrame: FrameLayout
    private lateinit var room: RoomView
    private lateinit var glass: CardGlass
    private lateinit var dim: RestDim
    private lateinit var standby: StandbyScreen
    private lateinit var setup: SetupScreen
    private lateinit var owners: OwnerScreens
    private lateinit var browser: Browser
    private lateinit var full: FullPage
    private lateinit var captionPictures: CaptionPictures
    /** A web page or a picture covers the room. */
    private val pageOrFull get() = browser.isOpen || full.isOpen
    private lateinit var perimeterView: PerimeterFrameView
    private lateinit var banner: ResultBanner

    private val markArt by lazy { MarkArt(this) }
    private lateinit var mark: MuseMark
    private lateinit var volume: VolumeKeys
    private lateinit var micHint: MicHint

    // The conversation with Muse, and the calls of the phone and of Muse.
    private val opening = CallOpening()
    private lateinit var callScreen: CallScreen
    private lateinit var videoStage: VideoStage
    private lateinit var callWidget: CallWidget
    private lateinit var ringCard: RingCard
    private lateinit var cardWindow: CardWindow

    // What the screen shows for the state, see [renderState].
    private val still = StillPicture(uiScope) { renderNow() }
    private val edge = EdgeLight { ms -> perimeterView.postDelayed({ renderNow() }, ms) }
    private val loop = SceneLoop()
    private val offlineTick = Runnable { renderNow() }
    private val outage = LinkOutage { ms ->
        if (ms == null) rootFrame.removeCallbacks(offlineTick) else rootFrame.postDelayed(offlineTick, ms)
    }
    private var lastStage: ScreenStage? = null
    private var lastMuted: Boolean? = null

    // Rest, and what the owner does to the screen.
    private val restHost: RestHost = object : RestHost {
        override val state get() = app.state.value
        override val callAsked get() = app.phone.callOut.card.value != null
        override val covered get() = owners.cover
        override val pageOpen get() = pageOrFull
        // With sound. The phone's music plays there too as far as Android tells, so with that on it cannot be known.
        override val pagePlays get() = pageOrFull &&
            !app.music.state.value.playing &&
            getSystemService(AudioManager::class.java)?.isMusicActive == true
        override val recordingVoice get() = app.wake.enrollment.active
        override val restMinutes get() = owners.restTime.let { if (it.enabled) it.minutes else null }
        override fun setResting(on: Boolean, listens: Boolean) {
            MuseRoomsRuntime.setResting(on, listens)
            if (on && !listens) owners.restBegins()
        }
        override fun closePage() { full.close(); app.pages.close() }
        override fun closeCovers() = owners.closeAll()
    }
    private val rest: RestKeeper = RestKeeper(restHost, SystemClock::elapsedRealtime)
    private val touches = TouchGate(rest)
    private val topButton = TopButton()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(io.github.muserooms.admin.PreviewLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        geo = readScreenGeometry(this)
        fullScreen.wake()

        MuseRoomsRuntime.initialize(this)
        MuseRoomsService.start(this)

        blockLocalServiceWorkers()
        buildLayout()
        fullScreen.hideBars()
        window.decorView.post { fullScreen.hideBars() }
        if (!AppPermissions.ask(this)) MuseRoomsRuntime.refreshPermissions()

        followState()
        followRoom()
        uiScope.launch { app.notices.shown.collect { list -> rest.notices(list.mapTo(HashSet()) { it.id }) } }
        standby.follow(uiScope)
        captionPictures.follow(uiScope, callScreen::picturesChanged)
        PicturesPage(full, app.pictures.full) { media, place -> chatPicture(this, app.pictures.file(media), media, place) }.follow(uiScope)
        uiScope.launch { app.widgets.widgets.collect { owners.questions.askWidgetHosts() } }
        owners.follow()
        uiScope.launch { CallFailureCard(this@MainActivity, owners.cards, app.state, app.talk, rest::wakeForQuestion).follow() }
        browser.follow(uiScope, onOpen = rest::usedAwake, onClose = rest::gone, onChanged = ::renderNow)
        clockJob = uiScope.launch { while (isActive) { everySecond(); delay(1000L - System.currentTimeMillis() % 1000L) } }
    }

    private fun followState() {
        // The mic level changes 25 times a second in a call; only the visualizer needs it,
        // so the rest of the screen renders only when something else changes.
        uiScope.launch { app.state.map { it.copy(micRms = 0) }.distinctUntilChanged().collect(::renderState) }
        uiScope.launch {
            app.state.map { it.micRms }.distinctUntilChanged().collect { rms ->
                callScreen.setLevel(rms)
                videoStage.setLevel(app.state.value, rms)
                mark.setLevel(rms)
            }
        }
        // A request that came during a call is asked about once the call is over.
        uiScope.launch {
            app.state.map { it.callPhase == CallPhase.IDLE && !it.resting }.distinctUntilChanged().collect { free -> if (free) owners.questions.askWidgetHosts() }
        }
        uiScope.launch { MuseBusy.at.collect { mark.refresh() } }
        // A tap or "Hey Muse" while the device the owner set is away: the edge glows red once.
        uiScope.launch { MuseRoomsRuntime.talkRefused.collect { perimeterView.flash(MARK_MUTED) } }
        uiScope.launch { app.updater.notInstalled.collect { banner.show(getString(R.string.settings_update_not_installed)) } }
    }

    private fun followRoom() {
        uiScope.launch {
            app.scene.background.collect { bg ->
                room.setScene(bg.file, bg.kind == SceneKind.VIDEO)
                // A new scene drops its state loop: choose it again for the new one.
                loop.forget()
                renderNow()
            }
        }
        uiScope.launch {
            app.scene.cues.collect { cue ->
                rest.usedAwake()
                when (cue) {
                    is RoomCue.Act -> room.playAction(cue.file)
                }
            }
        }
    }

    /** On the whole second, so the clock never runs late and the check of the half minute hits. */
    private fun everySecond() {
        rest.tick()
        standby.everySecond()
        callWidget.refresh()
        if (System.currentTimeMillis() / 1000 % 30 == 0L) app.scene.refreshTime()
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        fullScreen.wake()
        fullScreen.hideBars()
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        volume.listen()
        renderNow()
        fullScreen.hideBars()
        Kiosk.of(this).enter(Kiosk.ActivityScreen(this))
        MuseRoomsRuntime.refreshPermissions()
        commandSettings.resumed()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        fullScreen.hideBars()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) fullScreen.hideBars()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when (BackStep.of(app.state.value, owners.pinOpen, owners.settingsOpen, browser.panel.visibility == View.VISIBLE, full.isOpen)) {
            BackStep.CLOSE_PIN -> return owners.closePin()
            BackStep.CLOSE_SETTINGS -> return owners.closeSettings()
            BackStep.CLOSE_FULL -> return full.close()
            BackStep.PAGE_BACK -> return browser.back()
            BackStep.HANG_UP -> {
                MuseRoomsRuntime.hangupCall(EndReason.BACK_BUTTON)
                return
            }
            BackStep.LEAVE_SETUP -> return app.pairing.openSetupStep(null)
            BackStep.STAY -> return
            BackStep.SYSTEM -> Unit
        }
        @Suppress("DEPRECATION")
        super.onBackPressed()
    }

    override fun onPause() {
        volume.stopListening()
        commandSettings.paused()
        resumed = false
        super.onPause()
        room.setActive(false)
    }

    override fun onDestroy() {
        if (::ringCard.isInitialized) ringCard.release()
        mark.release()
        standby.release()
        callWidget.destroy()
        owners.release()
        browser.release()
        full.release()
        room.release()
        videoStage.release()
        clockJob?.cancel()
        uiScope.cancel()
        super.onDestroy()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        MuseRoomsService.start(this)
        MuseRoomsRuntime.refreshPermissions()
    }

    private fun buildLayout() {
        rootFrame = FrameLayout(this).apply {
            setBackgroundColor(0xFF11172E.toInt())
        }
        fullScreen.follow(rootFrame, geo)
        val layers = ScreenLayers(rootFrame)
        val whole = { FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT) }
        fun canvas(layer: ScreenLayer, view: View) = layers.add(layer, view, geo.canvasParams(view))
        owners = OwnerScreens(this, rootFrame, geo, uiScope, app, { markArt.plain(MUSE_BLUE, false) }, ownerHost)
        // Tapping anywhere on the scene (outside the buttons) starts a call.
        room = RoomView(this, geo).apply {
            setOnClickListener {
                when (TalkTap.of(app.state.value)) {
                    TalkTap.START -> app.talk.start()
                    TalkTap.MIC_HINT -> micHint.flash()
                    TalkTap.NOTHING -> Unit
                }
            }
        }
        room.onTap = { x -> onRoomTap(x) }
        // On the home screen a drag rests in one of three places: centre, or beside a side's widgets.
        room.snapStops = {
            // Elsewhere (a call, muse.ai) the scene springs back to where it rests.
            if (swipes()) SwipeLook.stops(geo.widgetShiftPx, geo.callShiftPx) else listOf(room.restShift)
        }
        room.onSnap = snap@{ to ->
            if (!swipes()) return@snap
            rest.used()
            standby.snapped(to)
        }
        room.onDrag = { on -> if (!on || app.state.value.effectiveStage == ScreenStage.STANDBY) standby.drag(on) }
        layers.add(ScreenLayer.ROOM, room, whole())

        glass = LiveGlass(room, room.scene)
        // A call, in the same window as the talk card; over it.
        ringCard = RingCard(this, geo.glass, uiScope, markArt.plain(Color.WHITE, false), ringHost, app.state, app.talk, app.phone) { still.bitmap }
        standby = StandbyScreen(this, geo, glass, fades, uiScope, app.state, standbyHost)
        callWidget = CallWidget(this, geo, glass, fades, standby.pages, standby.card, standby.nowPlaying, standby.music, app.widgets,
            conversing = { opening.open && app.state.value.effectiveStage == ScreenStage.CALL },
            onRoomDimmed = { mark.view.visibility = View.GONE })  // the next render brings it back after
        captionPictures = CaptionPictures(app.pictures, geo)
        callScreen = CallScreen(this, geo, uiScope, fades, callWidget, app.state, app.talk, captionPictures::of, app.pictures.full::open, ::interruptIfSpeaking)
        setup = SetupScreen(this, geo, markArt.plain(MUSE_BLUE, false), still, setupHost, app.state, app.pairing)

        perimeterView = PerimeterFrameView(this).apply {
            voiceLevel = { m ->
                if (m == PerimeterFrameView.SignalMode.SPEAKING) io.github.muserooms.talk.VoiceLevel.current()
                else (app.state.value.micRms / 1800f).coerceIn(0f, 1f)
            }
        }
        dim = RestDim(this, window, fades)
        layers.add(ScreenLayer.REST_SHADE, dim.shade, whole())
        layers.add(ScreenLayer.WIDGET_SCRIM, callWidget.scrim, whole())
        videoStage = VideoStage(this, geo, app.talk)
        layers.add(ScreenLayer.VIDEO, videoStage.view, whole())
        // One window for the talk card and the call's card, under both layers' contents: it follows
        // whichever is up, so a call started from the talk card keeps the same window.
        val cardLayer = FrameLayout(this)
        cardWindow = CardWindow(this, glass)
        geo.glass.let { cardLayer.place(cardWindow.view, it.x, it.y, it.w, it.h) }
        canvas(ScreenLayer.WINDOW, cardLayer)
        canvas(ScreenLayer.HOME, standby.view)
        canvas(ScreenLayer.CONVERSATION, callScreen.view)
        canvas(ScreenLayer.CALL_CARD, ringCard.layer)
        val windowContents = listOf(
            CardWindow.Content(callScreen.view, callScreen.window.card) { callScreen.onWhite },
            CardWindow.Content(ringCard.layer, ringCard.view) { videoStage.open },
            CardWindow.Content(standby.view, standby.talkCard.view),
        )
        rootFrame.viewTreeObserver.addOnPreDrawListener { cardWindow.follow(windowContents); true }
        // Over the call layer, not in it: the way out shows from the moment a call starts,
        // before the conversation card. At the screen's lower right, the card's corner.
        callScreen.window.corner.let { layers.add(ScreenLayer.HANG_UP, callScreen.hangUp, geo.scaledParams(callScreen.hangUp, it.x, it.y, it.w, it.h)) }
        canvas(ScreenLayer.SETUP, setup.view)
        browser = Browser(this, geo, app.pages, rest::used)
        layers.add(ScreenLayer.PAGE, browser.panel, whole())
        full = FullPage(this, geo) { if (full.isOpen) rest.usedAwake() else rest.gone(); renderNow() }
        layers.add(ScreenLayer.FULL, full.view, whole())
        // Muse's mark, top left on every screen; its colour tells online or offline.
        mark = MuseMark(this, markArt) { app.state.value }
        geo.mark.let { layers.add(ScreenLayer.MARK, mark.view, geo.scaledParams(mark.view, it.x, it.y, it.w, it.h)) }
        micHint = MicHint(this, fades) { app.state.value }
        // Centred under the button: the pill is up to MIC_HINT_W wide.
        layers.add(ScreenLayer.MARK, micHint.view, geo.scaledParams(micHint.view, MIC_BUTTON_X - MIC_HINT_W / 2, 2, MIC_HINT_W, 46))
        val volumeHud = VolumeHud(this)
        volume = VolumeKeys(this, volumeHud, app.phone, app.volume)
        layers.add(ScreenLayer.MARK, volumeHud.view, geo.scaledParams(volumeHud.view, (geo.designW - VOLUME_HUD_W) / 2, 20, VOLUME_HUD_W, 48))
        mark.view.setOnClickListener {
            if (app.state.value.effectiveStage == ScreenStage.CALL) return@setOnClickListener
            rest.used()
            owners.openSettings()
        }
        // iPhone notices sit over the clock and over the mark, under the settings.
        canvas(ScreenLayer.NOTICES, standby.noticeLayer)
        canvas(ScreenLayer.SETTINGS, owners.overlay)
        layers.add(ScreenLayer.EDGE, perimeterView, whole())
        layers.add(ScreenLayer.REST_SCRIM, dim.scrim, whole())
        banner = ResultBanner(this, geo)
        canvas(ScreenLayer.RESULT, banner.layer)

        setContentView(rootFrame)
        standby.updateClockText()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_F12) {
            if (topButton.shortPress(event.action, event.repeatCount, event.eventTime) { app.state.value.hardwareMicMuted }) rest.toggle()
            return true
        }
        // The hardware keys change the media volume without Android's panel.
        val up = event.keyCode == KeyEvent.KEYCODE_VOLUME_UP
        if (!up && event.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_DOWN) volume.press(up)
        return true
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean =
        touches.takes(event.actionMasked) || super.dispatchTouchEvent(event)

    /** A tap on the talk card: a call starts, straight to the captions, as after a tap in a call. */
    private fun talkFromCard() {
        when (TalkTap.of(app.state.value)) {
            TalkTap.START -> {
                val talkCard = standby.talkCard
                val wasOpen = opening.open
                val wasCalled = talkCard.calledAt
                opening.open = true
                // The card is already where the call's card goes: it becomes that card in place.
                talkCard.calledAt = SystemClock.elapsedRealtime()
                // Refused (just hung up, or the phone is away): nothing changes, so neither does the card.
                if (!app.talk.start()) {
                    opening.open = wasOpen
                    talkCard.calledAt = wasCalled
                }
            }
            TalkTap.MIC_HINT -> micHint.flash()
            TalkTap.NOTHING -> Unit
        }
    }

    /** What the home screen sees of this one and asks of it. */
    private val standbyHost = object : StandbyHost {
        override val conversing get() = opening.open
        override val ringShown get() = ringCard.shown
        override val pageOpen get() = pageOrFull
        override val wakeUnreadable get() = app.wake.word.value.unreadable
        override val notices get() = app.notices
        override val music get() = app.music
        override val widgets get() = app.widgets
        override val scheduled get() = app.scheduled
        override val newerVersion get() = app.updater.available.value?.version
        override val noticesAllowed get() = noticesAllowed(app.state.value.effectiveStage,
            homeBusy = standby.talkCard.open || ringCard.shown || standby.dragged, settingsOpen = owners.settingsOpen, pageOpen = pageOrFull)
        override var lastUsedMs
            get() = rest.lastUsedMs
            set(value) { rest.lastUsedMs = value }
        override val lastTalk get() = callScreen.lastTalk
        override val inCall get() = callWidget
        override val sceneKey get() = room.sceneKey
        override fun cornerLuma(right: Boolean) =
            if (right) room.cornerLuma(geo.designW - 380, 0, geo.designW, 180, geo.designW, geo.designH)
            else room.cornerLuma(spaceW = geo.designW, spaceH = geo.designH)
        override fun used() = rest.used()
        override fun tapped(x: Float) = onRoomTap(x)
        override fun talk() = talkFromCard()
        override fun noticeTapped(tap: StandbyNotice.Tap) = onNoticeTap(tap)
        override fun openWifi() { owners.gate.withOwner { startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) } }
        override fun render(st: MuseRoomsUiState) = renderState(st)
    }

    /** What the call card asks of this screen. */
    private val ringHost = object : RingHost {
        override fun touched() = rest.used()
        override fun withOwner(question: Any, action: () -> Unit) { owners.gate.withOwner(question, action = action) }
        override fun wake() = rest.wakeForPhone()
        override fun callComes() { rest.wakeForPhone(); rootFrame.post { uncoverCall() } }
        // A widget's question may have waited for the call to end.
        override fun callEnds() { rootFrame.post { owners.questions.askWidgetHosts() } }
        override fun noCall() = rest.restAgain()
        override fun leaveTalkLook() = standby.setTalkLook(false)
        override fun shownChanged() {
            standby.ringChanged()
            renderNow()
        }
    }

    private val setupHost = object : SetupHost {
        override val pinIsSet get() = owners.pinIsSet
        override fun touched() = rest.used()
        override fun enterToken() = owners.enterToken()
        override fun setNewPin(onSet: () -> Unit) = owners.setNewPin(onSet)
    }

    private val ownerHost = object : OwnerHost {
        override fun touched() = rest.used()
        override fun wake() = rest.wakeForQuestion()
        override fun closePage() { full.close(); browser.putAway() }
        override fun message(text: String) = banner.show(text)
        override fun changed() = renderNow()
    }

    /** A call begins: what lies over its card goes, or nobody could see who calls, answer or hang up. */
    private fun uncoverCall() {
        full.close()
        browser.putAway()
        owners.closeAll()
    }

    /** On the home screen a swipe moves the scene from place to place. */
    private fun swipes() = app.state.value.effectiveStage == ScreenStage.STANDBY && !pageOrFull && !ringCard.holdsRoom()

    /** The microphone is off while Muse speaks, so a tap on the screen is how to cut in. */
    private fun interruptIfSpeaking() {
        if (app.state.value.callPhase == CallPhase.SPEAKING) MuseRoomsRuntime.bargeInCall()
    }

    /** A tap on the room at [x] px. */
    private fun onRoomTap(x: Float) {
        rest.used()
        val st = app.state.value
        val tap = RoomTap.of(st, opening.open, x, room::characterSpan, ringCard::holdsRoom, standby.talkCard.open, standby.side, standby::hasWidget)
        when (tap) {
            RoomTap.Nothing -> Unit
            RoomTap.Interrupt -> interruptIfSpeaking()
            RoomTap.OpenCall -> { opening.open = true; renderState(st) }
            RoomTap.Muse -> room.performClick()
            is RoomTap.TalkCard -> standby.lookAtTalk(tap.show)
            is RoomTap.Side -> standby.lookAt(tap.right)
        }
    }

    private fun renderNow() = renderState(app.state.value)

    /** Puts [st] on the screen: [ScreenPlan] and the small rules beside it say what shows, and this shows it. */
    private fun renderState(st: MuseRoomsUiState) {
        // A delayed re-render may still arrive after onDestroy.
        if (isDestroyed) return
        standby.followPreview(st)
        outage.follow(st)
        val callAsked = app.phone.callOut.card.value != null
        if (opening.follow(st, asking = callAsked, now = SystemClock.uptimeMillis())) {
            rootFrame.postDelayed({ renderNow() }, CallOpening.WAIT_MS + 16)
        }
        val plan = ScreenPlan(st, opening.open, stageChanged = st.effectiveStage != lastStage,
            settingsOpen = owners.settingsOpen, pageOpen = browser.isOpen, fullOpen = full.isOpen, callAsked = callAsked) {
            app.scene.actionFile("sleep")
        }
        if (plan.stage != ScreenStage.STANDBY || !st.isPaired) owners.dismissPickers()
        if (plan.stage != lastStage) {
            lastStage = plan.stage
            fullScreen.hideBars()
            if (!plan.settings) owners.hideSettings()
            if (plan.stage == ScreenStage.CALL) {
                callScreen.reset()
                videoStage.reset()
                owners.conversationBegins()
            }
        }
        renderEdgeAndRest(st, plan)
        standby.view.fadeTo(plan.home, rise = 12f)
        ringCard.layer.fadeTo(plan.callCard, rise = 12f)
        renderCall(plan)
        setup.view.fadeTo(plan.setup)
        still.follow(st.avatarAssets)
        browser.panel.fadeTo(plan.page, ms = 360L)
        full.view.fadeTo(plan.full, ms = 360L)
        mark.update(st, plan.mark && callWidget.shown == null)
        micHint.update(st)
        // The moment the mic goes off the edge glows red, like the device's own light, then clears.
        if (st.hardwareMicMuted && lastMuted == false && !plan.setup) perimeterView.flash(MARK_MUTED)
        lastMuted = st.hardwareMicMuted
        renderRoom(st, plan)

        when (plan.stage) {
            ScreenStage.STANDBY -> standby.render(st, StandbyFacts(
                outage = outage.long(st, SystemClock.elapsedRealtime()), avatarWaited = room.waiting, roomless = room.centred, hasScene = room.hasScene))
            ScreenStage.CALL -> {
                standby.hideNotice()
                callScreen.render(st, still.bitmap, room.hasScene)
                if (plan.liveVideo) videoStage.render(st, still.bitmap)
            }
            ScreenStage.SETUP -> setup.render(st)
        }
        owners.render(st)
        standby.renderNotices()
        standby.followPhone(st.phoneCalls.busy)
        ringCard.render(st)
        if (resumed) setup.offerNew(st)
    }

    private fun renderEdgeAndRest(st: MuseRoomsUiState, plan: ScreenPlan) {
        dim.setLow(plan.low)
        val light = edge.follow(st, SystemClock.elapsedRealtime())
        perimeterView.setSignal(light, plan.low)
        perimeterView.setCountdown(if (light == PerimeterFrameView.SignalMode.LISTENING) st.hangupSeconds else 0)
        dim.setShade(plan.resting, sleepClip = plan.sleepClip != null)
    }

    private fun renderCall(plan: ScreenPlan) {
        val talkCard = standby.talkCard
        val fromTalkCard = talkFlipDue(talkCard.calledAt, SystemClock.elapsedRealtime())
        if (plan.conversation && !callScreen.window.shown && fromTalkCard) {
            // Started from the talk card: the call's card is already in place, so no slide or fade in.
            talkCard.calledAt = 0L
            callScreen.appear()
            talkCard.giveWay()
        }
        if (!plan.conversation && !fromTalkCard) talkCard.calledAt = 0L
        callScreen.show(plan.conversation, plan.canHangUp)
        videoStage.show(plan.videoInView)
        callWidget.update(plan.conversation)
    }

    private fun renderRoom(st: MuseRoomsUiState, plan: ScreenPlan) {
        room.setActive(resumed && plan.roomPlays)
        room.setCall(plan.conversation)
        // Muse is in the live video then.
        room.setFrameHidden(plan.videoInView)
        val widget = standby.widget
        room.setRestShift(when (MuseStand.of(plan, card = standby.talkCard.open || ringCard.shown, widget?.right, standby.noticeSide)) {
            MuseStand.MIDDLE -> 0f
            MuseStand.BESIDE_CARD -> -geo.callShiftPx
            MuseStand.BESIDE_LEFT_WIDGET -> geo.widgetShiftPx
            MuseStand.BESIDE_RIGHT_WIDGET -> -geo.widgetShiftPx
        })
        loop.follow(st, plan.conversation, asleep = plan.sleepClip != null, ringCard.shown, standby.music.playsInRoom) { app.scene.actionFile(it) != null }
            ?.let { due ->
                room.setStateLoop(when (due) {
                    "idle" -> null
                    "sleep" -> plan.sleepClip
                    else -> app.scene.actionFile(due)
                })
            }
        room.setLoading(st.errorSeverity == ErrorSeverity.NONE && st.avatarLoading)
        room.setCentred(museAlone(plan, st, room.hasScene, widget != null))
        room.setAvatar(still.bitmap, avatarClip(st.callPhase, st.avatarAssets))
    }

    private fun onNoticeTap(tap: StandbyNotice.Tap) {
        when (tap) {
            StandbyNotice.Tap.PLAYER -> Unit  // the home screen's own
            // A newer version: the settings, at the update row.
            StandbyNotice.Tap.UPDATE -> owners.openUpdate()
            // The settings, where the wake word is chosen.
            StandbyNotice.Tap.WAKE_WORD -> owners.openWakeWord()
            StandbyNotice.Tap.PAIR_AGAIN -> app.pairing.openSetupStep(2)
            StandbyNotice.Tap.RECONNECT -> MuseRoomsRuntime.reconnectNow()
            StandbyNotice.Tap.TALK -> app.talk.start()
            StandbyNotice.Tap.MIC_HINT -> micHint.flash()
        }
    }

    private fun View.fadeTo(show: Boolean, ms: Long = 420L, rise: Float = 0f) = fades.fade(this, show, ms, rise)
}
