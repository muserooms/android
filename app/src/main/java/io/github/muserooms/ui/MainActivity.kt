package io.github.muserooms.ui

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageView
import io.github.muserooms.R
import io.github.muserooms.ask.CommandPermissions
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.OwnerAsk
import io.github.muserooms.kiosk.Kiosk
import io.github.muserooms.music.Music
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.phone.CallOut
import io.github.muserooms.phone.recording.RecordAsk
import io.github.muserooms.room.RoomControls
import io.github.muserooms.room.RoomCue
import io.github.muserooms.room.SceneKind
import io.github.muserooms.room.SpaceControls
import io.github.muserooms.room.WidgetControls
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.screen.fitScreenGeometry
import io.github.muserooms.screen.readScreenGeometry
import io.github.muserooms.service.MediaAccessService
import io.github.muserooms.service.MuseRoomsRuntime
import io.github.muserooms.service.MuseRoomsService
import io.github.muserooms.service.runtimeControls
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.ErrorSeverity
import io.github.muserooms.state.MuseBusy
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.ScreenStage
import io.github.muserooms.ui.browser.MuseWebPanel
import io.github.muserooms.ui.browser.PageBridge
import io.github.muserooms.ui.browser.PageCrashes
import io.github.muserooms.ui.call.CallFailureCard
import io.github.muserooms.ui.call.CallOpening
import io.github.muserooms.ui.call.CallScreen
import io.github.muserooms.ui.call.CallWidget
import io.github.muserooms.ui.call.CardWindow
import io.github.muserooms.ui.call.RingCard
import io.github.muserooms.ui.call.RingHost
import io.github.muserooms.ui.call.VideoStage
import io.github.muserooms.ui.common.Fades
import io.github.muserooms.ui.common.MUSE_BLUE
import io.github.muserooms.ui.common.PerimeterFrameView
import io.github.muserooms.ui.common.canvasParams
import io.github.muserooms.ui.common.place
import io.github.muserooms.ui.common.placeScaled
import io.github.muserooms.ui.common.talkFlipDue
import io.github.muserooms.ui.glass.LiveGlass
import io.github.muserooms.ui.input.BackStep
import io.github.muserooms.ui.input.HomeDrag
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
import io.github.muserooms.ui.rest.SuspendedScreen
import io.github.muserooms.ui.room.RoomView
import io.github.muserooms.ui.room.SceneLoop
import io.github.muserooms.ui.room.StillPicture
import io.github.muserooms.ui.settings.AppBadges
import io.github.muserooms.ui.settings.ConsentCards
import io.github.muserooms.ui.settings.MuseCards
import io.github.muserooms.ui.settings.OwnerGate
import io.github.muserooms.ui.settings.OwnerQuestions
import io.github.muserooms.ui.settings.PinPad
import io.github.muserooms.ui.settings.RestTime
import io.github.muserooms.ui.settings.SettingsHost
import io.github.muserooms.ui.settings.SettingsPickers
import io.github.muserooms.ui.settings.SettingsScreen
import io.github.muserooms.ui.settings.TokenDialog
import io.github.muserooms.ui.settings.VoiceCard
import io.github.muserooms.ui.setup.SetupHost
import io.github.muserooms.ui.setup.SetupScreen
import io.github.muserooms.ui.standby.CardGlass
import io.github.muserooms.ui.standby.ClockHost
import io.github.muserooms.ui.standby.HomeChrome
import io.github.muserooms.ui.standby.HomeClock
import io.github.muserooms.ui.standby.HomeLook
import io.github.muserooms.ui.standby.HomeScreen
import io.github.muserooms.ui.standby.LinkOutage
import io.github.muserooms.ui.standby.MuseWidgets
import io.github.muserooms.ui.standby.MusicFront
import io.github.muserooms.ui.standby.MusicHold
import io.github.muserooms.ui.standby.NOTICE_ICON
import io.github.muserooms.ui.standby.NOW_PLAYING_NAME
import io.github.muserooms.ui.standby.NoticeFacts
import io.github.muserooms.ui.standby.NoticePill
import io.github.muserooms.ui.standby.NowPlayingCard
import io.github.muserooms.ui.standby.OwnWidgets
import io.github.muserooms.ui.standby.PhoneMusic
import io.github.muserooms.ui.standby.PhoneNoticeCards
import io.github.muserooms.ui.standby.StandbyNotice
import io.github.muserooms.ui.standby.StandbyWidgets
import io.github.muserooms.ui.standby.TalkCard
import io.github.muserooms.ui.standby.WidgetCard
import io.github.muserooms.ui.standby.WidgetPages
import io.github.muserooms.ui.standby.WidgetStack
import io.github.muserooms.ui.standby.appBadge
import io.github.muserooms.ui.standby.blockLocalServiceWorkers
import io.github.muserooms.ui.standby.showNoticeIcon
import io.github.muserooms.ui.status.EdgeLight
import io.github.muserooms.ui.status.MIC_BUTTON_X
import io.github.muserooms.ui.status.MIC_HINT_W
import io.github.muserooms.ui.status.MicHint
import io.github.muserooms.ui.status.ResultBanner
import io.github.muserooms.ui.status.VOLUME_HUD_W
import io.github.muserooms.ui.status.VolumeHud
import io.github.muserooms.ui.status.VolumeKeys
import io.github.muserooms.update.AppUpdater
import io.github.muserooms.wake.VoiceRecorder
import io.github.muserooms.wake.WakeAsk
import io.github.muserooms.wake.WakeWords
import java.time.LocalDateTime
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
import kotlinx.coroutines.withContext

class MainActivity : Activity() {
    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var clockJob: Job? = null
    private var resumed = false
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
    private lateinit var standbyContainer: FrameLayout
    private lateinit var suspended: SuspendedScreen
    private lateinit var setup: SetupScreen
    private lateinit var settingsOverlay: FrameLayout
    private lateinit var musePanel: MuseWebPanel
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

    // The home screen.
    private val look = HomeLook()
    private lateinit var clock: HomeClock
    private lateinit var pill: NoticePill
    private lateinit var talkCard: TalkCard
    private lateinit var widgetPages: WidgetPages
    private lateinit var nowPlaying: NowPlayingCard
    private lateinit var music: MusicFront
    private lateinit var widgetStack: WidgetStack
    private lateinit var widgetCard: WidgetCard
    private lateinit var widgets: StandbyWidgets
    private lateinit var notices: PhoneNoticeCards

    // What the screen shows for the state, see [renderState].
    private val still = StillPicture(uiScope) { renderNow() }
    private val edge = EdgeLight { ms -> perimeterView.postDelayed({ renderNow() }, ms) }
    private val loop = SceneLoop()
    private val offlineTick = Runnable { renderNow() }
    private val outage = LinkOutage { ms ->
        if (ms == null) rootFrame.removeCallbacks(offlineTick) else rootFrame.postDelayed(offlineTick, ms)
    }
    private var lastStage: ScreenStage? = null
    private var lastPreviewTime: LocalDateTime? = null
    private var lastMuted: Boolean? = null

    companion object {
        /** Bars that come and go change the window for a moment. */
        private const val FIT_SCREEN_MS = 700L
        private const val REQ_PERMISSIONS = 2001
    }

    // Rest, and what the owner does to the screen.
    private val restHost: RestHost = object : RestHost {
        override val state get() = app.state.value
        override val callAsked get() = CallOut.card.value != null
        override val covered get() = settingsOverlay.visibility == View.VISIBLE || pinPad.isOpen || cards.anyShowing
        override val pageOpen get() = musePanel.isOpen
        // With sound. The phone's music plays there too as far as Android tells, so with that on it cannot be known.
        override val pagePlays get() = musePanel.isOpen &&
            !Music.state.value.playing &&
            getSystemService(AudioManager::class.java)?.isMusicActive == true
        override val recordingVoice get() = VoiceRecorder.enrollment.active
        override val restMinutes get() = if (restTime.enabled) restTime.minutes else null
        override fun setResting(on: Boolean, listens: Boolean) = MuseRoomsRuntime.setResting(on, listens)
        override fun closePage() = SpaceControls.close()
        override fun closeCovers() = this@MainActivity.closeCovers()
    }
    private val rest: RestKeeper = RestKeeper(restHost, SystemClock::elapsedRealtime)
    private val touches = TouchGate(rest)
    private val topButton = TopButton()
    private val drag = HomeDrag()

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(io.github.muserooms.admin.PreviewLocale.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        geo = readScreenGeometry(this)
        ensureScreenUnlockedAndAwake()

        MuseRoomsRuntime.initialize(this)
        MuseRoomsService.start(this)

        blockLocalServiceWorkers()
        buildLayout()
        applyImmersiveFullscreen()
        window.decorView.post { applyImmersiveFullscreen() }
        requestRuntimePermissionsIfNeeded()

        // The mic level changes 25 times a second in a call; only the visualizer needs it,
        // so the rest of the screen renders only when something else changes.
        uiScope.launch {
            app.state.map { it.copy(micRms = 0) }.distinctUntilChanged().collect { st ->
                renderState(st)
            }
        }
        uiScope.launch {
            app.state.map { it.micRms }.distinctUntilChanged().collect { rms ->
                callScreen.setLevel(rms)
                videoStage.setLevel(app.state.value, rms)
                mark.setLevel(rms)
            }
        }
        uiScope.launch {
            RoomControls.background.collect { bg ->
                room.setScene(bg.file, bg.kind == SceneKind.VIDEO)
                // A new scene drops its state loop: choose it again for the new one.
                loop.forget()
                renderNow()
            }
        }
        uiScope.launch { WidgetControls.widgets.collect { updateWidget(); questions.askWidgetHosts() } }
        uiScope.launch { PhoneNotices.shown.collect { list -> rest.notices(list.mapTo(HashSet()) { it.uid }); renderNotices() } }
        uiScope.launch { PhoneNotices.icons.collect { renderNotices() } }
        uiScope.launch { MuseReadGate.question.collect { questions.askMuseReads(it) } }
        uiScope.launch { CallOut.card.collect { askCallOut(it) } }
        uiScope.launch { CallFailureCard(this@MainActivity, cards, app.state, app.talk, rest::wakeForQuestion).follow() }
        uiScope.launch { WakeWords.state.collect { settings.renderWakeWord(it); renderNow() } }
        uiScope.launch { AppUpdater.notInstalled.collect { banner.show(getString(R.string.settings_update_not_installed)) } }
        uiScope.launch { VoiceRecorder.enrollment.session.collect { voiceCard.follow(it) } }
        uiScope.launch { WakeAsk.question.collect { q -> pinPad.drop(q); consents.askWakeWord(q) } }
        uiScope.launch { RecordAsk.question.collect { q -> pinPad.drop(q); if (q != null) consents.askRecordCalls() else consents.dismissRecordCalls() } }
        // A newer version found: the standby pill says so, and the settings row follows.
        uiScope.launch {
            kotlinx.coroutines.flow.combine(AppUpdater.available, AppUpdater.working, AppUpdater.autoHour, AppUpdater.autoOn) { _, _, _, _ -> }
                .collect { settings.renderUpdate(); renderNow() }
        }
        // A tap or "Hey Muse" while the device the owner set is away: the edge glows red once.
        uiScope.launch { MuseRoomsRuntime.talkRefused.collect { perimeterView.flash(MARK_MUTED) } }
        // A request that came during a call is asked about once the call is over.
        uiScope.launch {
            app.state.map { it.callPhase == CallPhase.IDLE && !it.resting }.distinctUntilChanged().collect { free -> if (free) questions.askWidgetHosts() }
        }
        uiScope.launch { MuseBusy.at.collect { mark.refresh() } }
        uiScope.launch {
            WidgetControls.shown.collect { shown ->
                // A widget asked for by name ("天気予報を表示して") comes forward over a look chosen earlier.
                if (shown != null && !opening.open) {
                    look.pick = null
                    look.side = null
                    look.centre = false
                    if (talkCard.open) setTalkLook(false)
                }
                // Asked for last: it takes the player's place.
                if (shown != null) callWidget.forgetPlayer()
                updateWidget()
            }
        }
        uiScope.launch { Music.putAway.collect { music.onPutAway(it) } }
        uiScope.launch { Music.stopping.collect { renderNow() } }
        uiScope.launch { Music.state.collect { music.onState(it) } }
        uiScope.launch { Music.art.collect { nowPlaying.bind() } }
        uiScope.launch { Music.queueAsked.collect { music.onQueueAsked(it) } }
        uiScope.launch { Music.voicePaused.collect { music.onVoicePaused(it) } }
        uiScope.launch { Music.asked.collect { music.onAsked(it) } }
        uiScope.launch {
            io.github.muserooms.room.BrowserControls.allowed.collect { musePanel.showControl(it) }
        }
        uiScope.launch {
            io.github.muserooms.room.BrowserControls.control.collect {
                musePanel.setMuseWorking(it == io.github.muserooms.room.BrowserControls.Control.MUSE)
            }
        }
        uiScope.launch {
            SpaceControls.open.collect { req ->
                rest.usedAwake()
                if (req != null) {
                    musePanel.open(req.url)
                } else {
                    // The page stays while the panel fades out, then goes.
                    musePanel.release(fadeMs = 420L)
                }
                renderNow()
            }
        }
        uiScope.launch {
            RoomControls.cues.collect { cue ->
                rest.usedAwake()
                when (cue) {
                    is RoomCue.Act -> room.playAction(cue.file)
                }
            }
        }
        clockJob = uiScope.launch {
            while (isActive) {
                updateClockText()
                rest.tick()
                // The notices sit outside the standby layout, over the widget column: they move with it.
                clock.drift(listOf(standbyContainer, notices.layer))
                updateClockInk()
                updateWidget()
                if (widgetCard.shown?.name == NOW_PLAYING_NAME || callWidget.playerShown) nowPlaying.bind()
                callWidget.refresh()
                if (System.currentTimeMillis() / 1000 % 30 == 0L) RoomControls.refreshTime()
                // Wake on the next whole second, so the clock never runs late and the % checks hit.
                delay(1000L - System.currentTimeMillis() % 1000L)
            }
        }
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        ensureScreenUnlockedAndAwake()
        applyImmersiveFullscreen()
    }

    private fun ensureScreenUnlockedAndAwake() {
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        getSystemService(KeyguardManager::class.java)?.requestDismissKeyguard(this, null)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        volume.listen()
        renderNow()
        applyImmersiveFullscreen()
        Kiosk.of(this).enter(Kiosk.ActivityScreen(this))
        MuseRoomsRuntime.refreshPermissions()
        val permissions = MuseRoomsRuntime.commandPermissions
        permissions.openSettings = ::openCommandSettings
        val command = permissions.takeOnReturn() ?: return
        uiScope.launch {
            val message = withContext(Dispatchers.IO) {
                command.retry(SystemClock.elapsedRealtime(), this@MainActivity) { name, params, owner ->
                    MuseRoomsRuntime.executeDeviceCommand(name, params, owner)
                }
            }
            banner.show(message)
        }
    }

    private fun openCommandSettings(command: CommandPermissions.Pending): Boolean {
        val intent = if (command.brightness) {
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:$packageName"))
        } else {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                ComponentName(this, MediaAccessService::class.java).flattenToString(),
            )
        }
        return try {
            startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        applyImmersiveFullscreen()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) applyImmersiveFullscreen()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when (BackStep.of(app.state.value, pinPad.isOpen, settingsOverlay.visibility == View.VISIBLE, musePanel.visibility == View.VISIBLE)) {
            BackStep.CLOSE_PIN -> return pinPad.close()
            BackStep.CLOSE_SETTINGS -> return setSettingsShown(false)
            BackStep.PAGE_BACK -> {
                if (!musePanel.back()) SpaceControls.close()
                return
            }
            BackStep.HANG_UP -> {
                MuseRoomsRuntime.hangupCall("back_button")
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
        MuseRoomsRuntime.commandPermissions.openSettings = null
        resumed = false
        super.onPause()
        room.setActive(false)
    }

    private fun setSettingsShown(shown: Boolean) {
        settingsOverlay.visibility = if (shown) View.VISIBLE else View.GONE
        if (shown) pickers.dropGoneChats() else owner.unlocked = false
        renderNow()
    }

    override fun onDestroy() {
        if (::ringCard.isInitialized) ringCard.release()
        mark.release()
        widgetCard.destroy()
        callWidget.destroy()
        questions.dismissHosts()
        io.github.muserooms.room.BrowserControls.bridge = null
        musePanel.release()
        room.release()
        videoStage.release()
        clockJob?.cancel()
        pickers.dismiss()
        tokenDialog.dismiss()
        uiScope.cancel()
        super.onDestroy()
    }

    /** Once the window has settled at a size the layout was not made for: makes it anew, for that size. */
    private val fitScreen = Runnable {
        val bars = rootFrame.rootWindowInsets?.isVisible(WindowInsets.Type.systemBars()) ?: true
        if (!isDestroyed && !bars && fitScreenGeometry(this, rootFrame.width, rootFrame.height)) recreate()
    }

    private fun applyImmersiveFullscreen() {
        window.insetsController?.let { ctrl ->
            ctrl.hide(WindowInsets.Type.statusBars() or WindowInsets.Type.navigationBars())
            ctrl.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun requestRuntimePermissionsIfNeeded() {
        val required = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                add(Manifest.permission.BLUETOOTH_ADVERTISE)
                add(Manifest.permission.BLUETOOTH_CONNECT)
            }
        }
        val needed = required.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }

        if (needed.isNotEmpty()) {
            requestPermissions(needed.toTypedArray(), REQ_PERMISSIONS)
        } else {
            MuseRoomsRuntime.refreshPermissions()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        MuseRoomsService.start(this)
        MuseRoomsRuntime.refreshPermissions()
    }

    private fun buildLayout() {
        rootFrame = FrameLayout(this).apply {
            addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                v.removeCallbacks(fitScreen)
                if (geo.misses(v.width, v.height)) v.postDelayed(fitScreen, FIT_SCREEN_MS)
            }
            setBackgroundColor(0xFF11172E.toInt())
        }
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
            val chosen = SwipeLook.at(to)
            look.side = chosen.side
            look.centre = chosen.centre
            setTalkLook(chosen.talkCard)
            look.pick = null
            drag.snapped()
            updateWidget()
        }
        room.onDrag = { on -> if (!on || app.state.value.effectiveStage == ScreenStage.STANDBY) hideHomeForDrag(on) }
        rootFrame.addView(room, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))

        glass = LiveGlass(room, room.scene)
        standbyContainer = buildStandbyLayout()
        callWidget = CallWidget(this, geo, glass, fades, widgetPages, widgetCard, nowPlaying, music,
            conversing = { opening.open && app.state.value.let { it.effectiveStage == ScreenStage.CALL && !it.talkHasVideo } },
            onRoomDimmed = { mark.view.visibility = View.GONE })  // the next render brings it back after
        callScreen = CallScreen(this, geo, uiScope, fades, callWidget, app.state, app.talk, onTap = ::interruptIfSpeaking)
        setup = SetupScreen(this, geo, markArt.plain(MUSE_BLUE, false), still, setupHost, app.state, app.pairing)
        suspended = SuspendedScreen(this, geo)
        settingsOverlay = settings.build()

        perimeterView = PerimeterFrameView(this).apply {
            voiceLevel = { m ->
                if (m == PerimeterFrameView.SignalMode.SPEAKING) io.github.muserooms.talk.VoiceLevel.current()
                else (app.state.value.micRms / 1800f).coerceIn(0f, 1f)
            }
        }
        dim = RestDim(this, window, fades)
        rootFrame.addView(dim.shade, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        rootFrame.addView(callWidget.scrim, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        videoStage = VideoStage(this, geo, app.talk)
        rootFrame.addView(videoStage.view, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        // One window for the talk card and the call's card, under both layers' contents: it follows
        // whichever is up, so a call started from the talk card keeps the same window.
        val cardLayer = FrameLayout(this)
        cardWindow = CardWindow(this, glass)
        geo.glass.let { cardLayer.place(cardWindow.view, it.x, it.y, it.w, it.h) }
        rootFrame.addView(cardLayer, geo.canvasParams(cardLayer))
        rootFrame.addView(standbyContainer, geo.canvasParams(standbyContainer))
        rootFrame.addView(callScreen.view, geo.canvasParams(callScreen.view))
        val windowContents = listOf(
            CardWindow.Content(callScreen.view, callScreen.window.card) { callScreen.onWhite },
            CardWindow.Content(standbyContainer, ringCard.view),
            CardWindow.Content(standbyContainer, talkCard.view),
        )
        rootFrame.viewTreeObserver.addOnPreDrawListener { cardWindow.follow(windowContents); true }
        // Over the call layer, not in it: the way out shows from the moment a call starts,
        // before the conversation card. At the screen's lower right, the card's corner.
        callScreen.window.corner.let { rootFrame.placeScaled(geo, callScreen.hangUp, it.x, it.y, it.w, it.h) }
        rootFrame.addView(setup.view, geo.canvasParams(setup.view))
        rootFrame.addView(suspended.view, geo.canvasParams(suspended.view))
        musePanel = MuseWebPanel(this, geo) { SpaceControls.close() }.apply { visibility = View.GONE }
        // Muse reads and uses the page shown; each step counts as use, so the browser stays open.
        io.github.muserooms.room.BrowserControls.bridge = PageBridge(musePanel, rest::used)
        rootFrame.addView(musePanel, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        // Muse's mark, top left on every screen; its colour tells online, offline or suspended.
        mark = MuseMark(this, markArt) { app.state.value }
        geo.mark.let { rootFrame.placeScaled(geo, mark.view, it.x, it.y, it.w, it.h) }
        micHint = MicHint(this, fades) { app.state.value }
        // Centred under the button: the pill is up to MIC_HINT_W wide.
        rootFrame.placeScaled(geo, micHint.view, MIC_BUTTON_X - MIC_HINT_W / 2, 2, MIC_HINT_W, 46)
        val volumeHud = VolumeHud(this)
        volume = VolumeKeys(this, volumeHud, app.phone)
        rootFrame.placeScaled(geo, volumeHud.view, (geo.designW - VOLUME_HUD_W) / 2, 20, VOLUME_HUD_W, 48)
        mark.view.setOnClickListener {
            if (app.state.value.effectiveStage == ScreenStage.CALL) return@setOnClickListener
            rest.used()
            openSettings()
        }
        // iPhone notices sit over the clock and over the mark, under the settings.
        notices = PhoneNoticeCards(this, geo, glass,
            onTouched = rest::used,
            onDismiss = PhoneNotices::remove,
            onReleased = ::renderNotices,
            onUpChanged = {
                clock.applyVisibility()
                // The scene pans for them, and back after.
                renderNow()
            })
        notices.layer.translationX = standbyContainer.translationX
        rootFrame.addView(notices.layer, geo.canvasParams(notices.layer))
        rootFrame.addView(settingsOverlay, geo.canvasParams(settingsOverlay))
        rootFrame.addView(perimeterView, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        rootFrame.addView(dim.scrim, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        banner = ResultBanner(this, geo)
        rootFrame.addView(banner.layer, geo.canvasParams(banner.layer))

        setContentView(rootFrame)
        updateClockText()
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

    // The room (RoomView) sits behind this; standby only adds the clock and a few quiet controls.
    private fun buildStandbyLayout() = FrameLayout(this).apply {
        clock = HomeClock(context, geo, clockHost)
        clock.addTo(this)
        pill = NoticePill(context, geo, fades)
        pill.addTo(this)
        // A widget Muse made sits under the small clock; Muse moves over on the scene to make room.
        buildCards()
        geo.widgetBox(full = false).let { place(widgetCard.view, it.x, it.y, it.w, it.h) }
        val window = geo.glass
        talkCard = TalkCard(context, ::talkFromCard)
        place(talkCard.view, window.x, window.y, window.w, window.h)
        // A call, in the same window; over the talk card.
        ringCard = RingCard(this@MainActivity, window, uiScope, markArt.plain(Color.WHITE, false), ringHost, app.state, app.talk, app.phone) { still.bitmap }
        place(ringCard.view, window.x, window.y, window.w, window.h)
        geo.widgetBox(full = false).let { place(widgetCard.dots, it.right + 4, it.y, 12, it.h) }
        clock.addMicTo(this)
        // Night mode turns on by itself after a while untouched, and settings open from the Muse
        // mark at top left, so the home screen has no buttons.
    }

    /** A tap on the talk card: a call starts, straight to the captions, as after a tap in a call. */
    private fun talkFromCard() {
        when (TalkTap.of(app.state.value)) {
            TalkTap.START -> {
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

    /** Makes the widget card, the music card on it, and what chooses between them. */
    private fun buildCards() {
        widgetPages = WidgetPages(this, uiScope, geo.paneW, onGone = ::replaceWidgetPage, onBroken = WidgetControls::refresh)
        nowPlaying = NowPlayingCard(this, geo.widgetBox(full = false), PhoneMusic, uiScope, { rest.lastUsedMs }, rest::used)
        music = MusicFront(PhoneMusic, MuseWidgets, home, look, nowPlaying, cacheDir, uiScope, SystemClock::elapsedRealtime)
        val own = OwnWidgets(cacheDir, { app.state.value.pinnedNotice }) { getString(it) }
        widgetStack = WidgetStack(MuseWidgets, music::entry, own::memo, own::howTo)
        widgetCard = WidgetCard(this, glass, widgetPages, nowPlaying,
            onTap = { x -> onRoomTap(x * geo.scale) },
            onFlip = { dir -> widgets.flip(dir) },
            onUpChanged = { clock.placeDate(); pill.place(widgetSide()) })
        widgets = StandbyWidgets(home, chrome, look, widgetStack, music, widgetCard)
    }

    /** What the cards see of this screen and ask of it. */
    private val home = object : HomeScreen {
        override val state get() = app.state.value
        override val callEngaged get() = opening.open
        override val ringShown get() = ringCard.shown
        override val talkLook get() = talkCard.open
        override val clear get() = !musePanel.isOpen && !pill.holdsWidgets
        override val widgetShown get() = widgetCard.shown
        override var lastInteractionMs
            get() = rest.lastUsedMs
            set(value) { rest.lastUsedMs = value }
        override val pillTrace get() = pill.trace
        override fun leaveTalkLook() = setTalkLook(false)
        override fun updateWidget() = this@MainActivity.updateWidget()
        override fun render(st: MuseRoomsUiState) = renderState(st)
        override fun showPlayerInCall() = callWidget.showPlayer()
        override fun putPlayerAwayInCall() = callWidget.putPlayerAway()
        override fun postDelayed(what: Runnable, ms: Long) { rootFrame.postDelayed(what, ms) }
        override fun removeCallbacks(what: Runnable) { rootFrame.removeCallbacks(what) }
    }

    private val chrome = object : HomeChrome {
        override val dragging get() = drag.holds(SystemClock.uptimeMillis())
        override fun move(right: Boolean, full: Boolean) = clock.move(right, full)
        override fun applyClockVisibility() = clock.applyVisibility()
    }

    private val clockHost = object : ClockHost {
        override val widget get() = widgetCard.shown
        override val widgetUp get() = widgetCard.up
        override val dragging get() = drag.on
        override val talkLook get() = talkCard.open
        override val clockCovered get() = talkCard.open || notices.up || ringCard.shown
        // A full-column widget takes the clock's place.
        // Bottom on the call card's bottom edge, so in a call the two line up without the widget moving.
        override fun placeWidget(right: Boolean, full: Boolean) {
            val box = geo.widgetBox(full).let { if (right) it.mirrored(geo.designW) else it }
            widgetCard.view.layoutParams = (widgetCard.view.layoutParams as FrameLayout.LayoutParams).apply {
                leftMargin = box.x; topMargin = box.y; width = box.w; height = box.h
            }
        }
    }

    /** Where the widget stands for the notice line: -1 left, 1 right, null for none. */
    private fun widgetSide(): Float? = if (widgetCard.up) widgetCard.outward() else null

    /** What the call card asks of this screen. */
    private val ringHost = object : RingHost {
        override fun touched() = rest.used()
        override fun withOwner(question: Any, action: () -> Unit) { owner.withOwner(question, action = action) }
        override fun wake() = rest.wakeForPhone()
        override fun callComes() { rest.wakeForPhone(); rootFrame.post { uncoverCall() } }
        // A widget's question may have waited for the call to end.
        override fun callEnds() { rootFrame.post { questions.askWidgetHosts() } }
        override fun noCall() = rest.restAgain()
        override fun leaveTalkLook() = setTalkLook(false)
        override fun shownChanged() {
            clock.applyVisibility()
            updateWidget()
            renderNotices()
            renderNow()
        }
    }

    private val setupHost = object : SetupHost {
        override val pinIsSet get() = ownerPin.isSet
        override fun touched() = rest.used()
        override fun enterToken() = tokenDialog.show()
        override fun setNewPin(onSet: () -> Unit) = owner.setNewPin(onSet)
    }

    private fun updateWidget() {
        if (::widgets.isInitialized) widgets.update()
    }

    /** The owner slid Muse left to the talk card: the last conversation, and a tap talks. */
    private fun setTalkLook(on: Boolean) {
        if (talkCard.open == on) return
        if (on) talkCard.show(callScreen.lastTalk, app.state.value.museName.ifBlank { getString(R.string.ring_muse_name) })
        else {
            talkCard.hide()
            // The clock faded out for the talk card; bring it back, or it stays invisible until the next move.
            clock.comeBack()
        }
        clock.applyVisibility()
        renderNow()
    }

    /** Shows [PhoneNotices.shown] where it is [noticesAllowed]. */
    private fun renderNotices() {
        if (!::notices.isInitialized) return
        val allowed = noticesAllowed(app.state.value.effectiveStage, homeBusy = talkCard.open || ringCard.shown || drag.on,
            settingsOpen = settingsOverlay.visibility == View.VISIBLE, pageOpen = musePanel.isOpen)
        notices.show(if (allowed) PhoneNotices.shown.value else emptyList(), PhoneNotices.icons.value,
            right = clock.right, columnFree = widgetCard.shown == null)
    }

    /** A call begins: what lies over its card goes, or nobody could see who calls, answer or hang up. */
    private fun uncoverCall() {
        if (musePanel.isOpen) SpaceControls.close()
        closeCovers()
    }

    /** The settings, the passcode pad and open questions; a question left like this counts as not answered. */
    private fun closeCovers() {
        pinPad.close()
        if (settingsOverlay.visibility == View.VISIBLE) setSettingsShown(false)
        pickers.dismiss()
        cards.dismissAll()
    }

    /** While the owner drags the scene, the clock and the widget step aside; they come back once it rests. */
    private fun hideHomeForDrag(on: Boolean) {
        if (on) drag.begin() else drag.end()
        renderNotices()
        if (on) {
            clock.stepAside()
            // The widget goes away outright once a drag starts; where the scene comes to rest
            // decides what shows next, and it comes in fresh.
            widgetCard.slide(false)
            widgetCard.dots.visibility = View.GONE
            return
        }
        // In step with the talk card on the other side.
        if (drag.settle(SystemClock.uptimeMillis())) updateWidget()
        // After the slide settles; a side change moves the clock on its own fade.
        rootFrame.postDelayed({
            if (drag.on) return@postDelayed
            if (!talkCard.open) clock.comeBack()
            updateWidget()
        }, 520L)
    }

    /** On the home screen a swipe moves the scene from place to place. */
    private fun swipes() = app.state.value.effectiveStage == ScreenStage.STANDBY && !musePanel.isOpen && !ringCard.holdsRoom()

    /** The microphone is off while Muse speaks, so a tap on the screen is how to cut in. */
    private fun interruptIfSpeaking() {
        if (app.state.value.callPhase == CallPhase.SPEAKING) MuseRoomsRuntime.bargeInCall()
    }

    /** A tap on the room at [x] px. */
    private fun onRoomTap(x: Float) {
        rest.used()
        val st = app.state.value
        val tap = RoomTap.of(st, opening.open, x, room::characterSpan, ringCard::holdsRoom, talkCard.open, look.side) { right ->
            val now = System.currentTimeMillis()
            val time = java.time.LocalTime.now()
            (if (right) WidgetControls.forSide(true, now, time) else widgetStack.left(now, time)) != null
        }
        when (tap) {
            RoomTap.Nothing -> Unit
            RoomTap.Interrupt -> interruptIfSpeaking()
            RoomTap.OpenCall -> { opening.open = true; renderState(st) }
            RoomTap.Muse -> room.performClick()
            is RoomTap.TalkCard -> {
                look.side = null
                look.centre = !tap.show
                setTalkLook(tap.show)
                updateWidget()
            }
            is RoomTap.Side -> {
                look.side = tap.right
                if (tap.right != null) look.centre = false
                updateWidget()
            }
        }
    }

    private val pageCrashes = PageCrashes()

    /** The widget's page is of no use any more: it goes, and loads again in a new one after a moment. */
    private fun replaceWidgetPage(gone: android.webkit.WebView) {
        val standby = widgetCard.letGo(gone)
        val call = callWidget.letGo(gone)
        (gone.parent as? ViewGroup)?.removeView(gone)
        gone.destroy()
        rootFrame.postDelayed({
            if (isDestroyed) return@postDelayed
            if (standby) widgetCard.reload()
            if (call) callWidget.reload()
        }, pageCrashes.wait(SystemClock.elapsedRealtime()))
    }

    private val ownerPin by lazy { io.github.muserooms.ask.OwnerPin.of(this) }
    private val restTime by lazy { RestTime(getSharedPreferences("display", MODE_PRIVATE)) }

    // The settings and the questions to the owner, over the other screens. Each is made once, when first needed.
    private val cards by lazy { MuseCards(this, geo.scale, rest::used) }
    private val pinPad by lazy {
        PinPad(this, rootFrame, geo, uiScope, { markArt.plain(MUSE_BLUE, false) }, rest::used) { questions.askWidgetHosts() }
    }
    private val owner by lazy {
        OwnerGate(this, ownerPin, pinPad, { app.state.value }) {
            if (settingsOverlay.visibility == View.VISIBLE) settings.render(app.state.value)
        }
    }
    private val pickers by lazy { SettingsPickers(this, uiScope, app) }
    private val questions: OwnerQuestions by lazy {
        OwnerQuestions(this, cards, owner, pinPad, uiScope, app.state, { pickers.isShowing }, rest::wakeForQuestion)
    }
    private val consents by lazy { ConsentCards(this, cards, owner, app.phone, rest::wakeForQuestion) }
    private val voiceCard by lazy { VoiceCard(this, cards, uiScope) }
    private val tokenDialog by lazy { TokenDialog(this, app.pairing) }
    private val settings: SettingsScreen by lazy {
        SettingsScreen(this, geo, uiScope, settingsHost, app, cards, pickers, tokenDialog, owner, ownerPin, restTime, appBadges)
    }
    private val settingsHost = object : SettingsHost {
        override fun touched() = rest.used()
        // Through setSettingsShown, so the room (paused under the settings) plays again.
        override fun close() = setSettingsShown(false)
        override fun message(text: String) = banner.show(text)
        override fun askRecordCalls() = consents.askRecordCalls()
    }
    private val appBadges = object : AppBadges {
        override fun badge(app: String, name: String, icon: Bitmap?, letterSize: Int, radius: Float) = appBadge(app, name, icon, letterSize, radius)
        override fun fill(badge: FrameLayout, icon: Bitmap) {
            badge.findViewWithTag<ImageView>(NOTICE_ICON)?.let { if (it.drawable == null) showNoticeIcon(it, icon) }
        }
    }

    /** Opens the settings for the owner; [then] turns to what they came for. */
    private fun openSettings(then: () -> Unit = {}) = owner.withOwner {
        owner.unlocked = true
        settings.render(app.state.value)
        setSettingsShown(true)
        then()
    }

    /** Muse is asked to call someone: the call card asks the owner, who answers there or by voice. */
    private fun askCallOut(card: CallOut.Card?) {
        pinPad.drop(card)
        OwnerAsk.callTarget = null
        if (card != null && !card.placing) {
            rest.wakeForQuestion()
            // The card is under a web page.
            if (musePanel.isOpen) SpaceControls.close()
            // A yes said aloud needs an owner no PIN is needed for.
            OwnerAsk.callTarget = { yes -> if (!yes || owner.trusted()) card.answer(yes) }
        }
        renderNow()
        if (card == null) questions.askWidgetHosts()
    }

    private fun updateNotice(): String =
        AppUpdater.available.value?.let { getString(R.string.standby_update_available, it.version) } ?: ""

    private fun updateClockText() {
        clock.setTime(app.state.value.previewTime ?: LocalDateTime.now())
    }

    /** The clock's ink follows the room behind it, while it shows. */
    private fun updateClockInk() {
        if (opening.open || !clock.laidOut || standbyContainer.visibility != View.VISIBLE) return
        clock.followScene(room.sceneKey) {
            if (clock.right) room.cornerLuma(geo.designW - 380, 0, geo.designW, 180, geo.designW, geo.designH)
            else room.cornerLuma(spaceW = geo.designW, spaceH = geo.designH)
        }
    }

    private fun renderNow() = renderState(app.state.value)

    /** Puts [st] on the screen: [ScreenPlan] and the small rules beside it say what shows, and this shows it. */
    private fun renderState(st: MuseRoomsUiState) {
        // A delayed re-render may still arrive after onDestroy.
        if (isDestroyed) return
        if (st.previewTime != lastPreviewTime) { lastPreviewTime = st.previewTime; updateClockText() }
        outage.follow(st)
        val callAsked = CallOut.card.value != null
        if (opening.follow(st, asking = callAsked, now = SystemClock.uptimeMillis())) {
            rootFrame.postDelayed({ renderNow() }, CallOpening.WAIT_MS + 16)
        }
        val plan = ScreenPlan(st, opening.open, stageChanged = st.effectiveStage != lastStage,
            settingsOpen = settingsOverlay.visibility == View.VISIBLE, pageOpen = musePanel.isOpen, callAsked = callAsked) {
            RoomControls.actionFile("sleep")
        }
        if (plan.stage != ScreenStage.STANDBY || !st.isPaired) pickers.dismiss()
        if (plan.stage != lastStage) {
            lastStage = plan.stage
            applyImmersiveFullscreen()
            if (!plan.settings) settingsOverlay.visibility = View.GONE  // inside renderState: no re-render
            if (plan.stage == ScreenStage.CALL) {
                callScreen.reset()
                videoStage.reset()
                // It would lie over the conversation, and its PIN would open the settings over it. Not inside this render.
                if (pinPad.isOpen) pinPad.view().let { v -> rootFrame.post { pinPad.close(v) } }
            }
        }
        renderEdgeAndRest(st, plan)
        standbyContainer.fadeTo(plan.home, rise = 12f)
        renderCall(plan)
        setup.view.fadeTo(plan.setup)
        still.follow(st.avatarAssets)
        musePanel.fadeTo(plan.page, ms = 360L)
        mark.update(st, plan.mark && callWidget.shown == null)
        micHint.update(st)
        // The moment the mic goes off the edge glows red, like the device's own light, then clears.
        if (st.hardwareMicMuted && lastMuted == false && !plan.setup) perimeterView.flash(MARK_MUTED)
        lastMuted = st.hardwareMicMuted
        renderRoom(st, plan)

        when (plan.stage) {
            ScreenStage.STANDBY -> if (!plan.suspended) renderStandby(st)
            ScreenStage.CALL -> {
                pill.hide()
                callScreen.render(st, still.bitmap, room.hasScene)
                if (plan.liveVideo) videoStage.render(st, still.bitmap)
            }
            ScreenStage.SETUP -> setup.render(st)
        }
        if (settingsOverlay.visibility == View.VISIBLE) settings.render(st) else owner.unlocked = false
        renderNotices()
        if (music.followPhone(st.phoneCalls.busy)) rootFrame.postDelayed({ updateWidget(); renderNow() }, MusicHold.SETTLED_MS + 50)
        ringCard.render(st)
        if (resumed) setup.offerNew(st)
    }

    private fun renderEdgeAndRest(st: MuseRoomsUiState, plan: ScreenPlan) {
        dim.setLow(plan.low)
        val light = edge.follow(st, SystemClock.elapsedRealtime())
        perimeterView.setSignal(light, plan.low)
        perimeterView.setCountdown(if (light == PerimeterFrameView.SignalMode.LISTENING) st.hangupSeconds else 0)
        suspended.setSleepClip(plan.sleepClip != null)
        suspended.view.fadeTo(plan.suspended)
        dim.setShade(plan.resting, sleepClip = plan.sleepClip != null)
    }

    private fun renderCall(plan: ScreenPlan) {
        val fromTalkCard = talkFlipDue(talkCard.calledAt, SystemClock.elapsedRealtime())
        if (plan.conversation && !callScreen.window.shown && fromTalkCard) {
            // Started from the talk card: the call's card is already in place, so no slide or fade in.
            talkCard.calledAt = 0L
            callScreen.appear()
            talkCard.giveWay()
        }
        if (!plan.conversation && !fromTalkCard) talkCard.calledAt = 0L
        callScreen.show(plan.conversation, plan.canHangUp)
        videoStage.show(plan.conversation && plan.liveVideo)
        callWidget.update(plan.captions)
    }

    private fun renderRoom(st: MuseRoomsUiState, plan: ScreenPlan) {
        room.setActive(resumed && plan.roomPlays)
        room.setCall(plan.conversation)
        // Muse is in the live video then.
        room.setFrameHidden(plan.liveVideo && plan.conversation)
        val widget = widgetCard.shown
        room.setRestShift(when (MuseStand.of(plan, card = talkCard.open || ringCard.shown, widget?.right, if (notices.up) clock.right else null)) {
            MuseStand.MIDDLE -> 0f
            MuseStand.BESIDE_CARD -> -geo.callShiftPx
            MuseStand.BESIDE_LEFT_WIDGET -> geo.widgetShiftPx
            MuseStand.BESIDE_RIGHT_WIDGET -> -geo.widgetShiftPx
        })
        loop.follow(st, plan.conversation, asleep = plan.sleepClip != null, ringCard.shown, music.playsInRoom) { RoomControls.actionFile(it) != null }
            ?.let { due ->
                room.setStateLoop(when (due) {
                    "idle" -> null
                    "sleep" -> plan.sleepClip
                    else -> RoomControls.actionFile(due)
                })
            }
        room.setLoading(st.errorSeverity == ErrorSeverity.NONE && st.avatarLoading)
        room.setCentred(museAlone(plan, st, room.hasScene, widget != null))
        room.setAvatar(still.bitmap, avatarClip(st.callPhase, st.avatarAssets))
    }

    private fun renderStandby(st: MuseRoomsUiState) {
        val notice = StandbyNotice.of(st, NoticeFacts(
            outage = outage.long(st, SystemClock.elapsedRealtime()),
            avatarWaited = room.waiting,
            roomless = room.centred,
            talkCard = talkCard.open,
            wakeUnreadable = WakeWords.state.value.unreadable,
            track = music.notice(),
            update = updateNotice(),
        )) { getString(it) }
        pill.show(notice, widgetSide(), onTap = { onNoticeTap(notice.tap) }) { startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
        clock.setMicOff(st.hardwareMicMuted)
        clock.settle()
        // The empty room is white: deep ink from the first frame, not after the next brightness check.
        if (!room.hasScene && clock.laidOut && !opening.open) clock.setInk(dark = true)
    }

    private fun onNoticeTap(tap: StandbyNotice.Tap) {
        when (tap) {
            // The track on the notice line: its card comes up, to play from the screen.
            StandbyNotice.Tap.PLAYER -> { music.bring(); updateWidget() }
            // A newer version: the settings, at the update row (behind the passcode, as always).
            StandbyNotice.Tap.UPDATE -> openSettings { settings.showUpdate() }
            // The settings, where the wake word is chosen.
            StandbyNotice.Tap.WAKE_WORD -> openSettings { settings.showWakeWord() }
            StandbyNotice.Tap.PAIR_AGAIN -> app.pairing.openSetupStep(2)
            StandbyNotice.Tap.RECONNECT -> MuseRoomsRuntime.reconnectNow()
            StandbyNotice.Tap.TALK -> app.talk.start()
            StandbyNotice.Tap.MIC_HINT -> micHint.flash()
        }
    }

    private fun View.fadeTo(show: Boolean, ms: Long = 420L, rise: Float = 0f) = fades.fade(this, show, ms, rise)
}
