package io.github.muserooms.ui.standby

import android.app.Activity
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import android.widget.FrameLayout
import io.github.muserooms.R
import io.github.muserooms.music.MusicPlayer
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.notice.scheduled.NoticeControls
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.ui.browser.PageCrashes
import io.github.muserooms.ui.common.Fades
import io.github.muserooms.ui.common.place
import io.github.muserooms.ui.glass.CardGlass
import io.github.muserooms.ui.input.HomeDrag
import io.github.muserooms.ui.input.SwipeLook
import io.github.muserooms.widget.WidgetControls
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** What the home screen needs of the whole one. */
internal interface StandbyHost {
    /** The conversation's screen is up. */
    val conversing: Boolean
    /** The call card is up. */
    val ringShown: Boolean
    val pageOpen: Boolean
    /** The owner's own wake word is in use, but cannot run. */
    val wakeUnreadable: Boolean
    val notices: PhoneNotices
    val music: MusicPlayer
    val widgets: WidgetControls
    val scheduled: NoticeControls
    /** Of the app, when there is one to install. */
    val newerVersion: String?
    /** Nothing keeps the phone's notices off the screen. */
    val noticesAllowed: Boolean
    /** When the owner last used the screen (elapsedRealtime). */
    var lastUsedMs: Long
    /** The words of the last conversation. */
    val lastTalk: String
    /** The widget beside the captions of a conversation. */
    val inCall: WidgetInCall
    /** Tells one scene of the room from another. */
    val sceneKey: Long

    /** How bright the room is behind the clock at this side. */
    fun cornerLuma(right: Boolean): Float?
    fun used()
    /** The room was tapped at [x] px, through a widget. */
    fun tapped(x: Float)
    /** The talk card was tapped. */
    fun talk()
    /** The notice line was tapped, where it asks for something outside the home screen. */
    fun noticeTapped(tap: StandbyNotice.Tap)
    /** The notice line was held down while there is no network: Android's Wi-Fi settings, for the owner. */
    fun openWifi()
    fun render(st: MuseRoomsUiState)
}

/** The widget of a conversation, as the home screen sees it: both show the same pages and the same player. */
internal interface WidgetInCall {
    val playerShown: Boolean
    fun showPlayer()
    fun putPlayerAway()
    fun forgetPlayer()
    /** Its page is [gone] and no longer of use; true if it was the one shown here. */
    fun letGo(gone: WebView): Boolean
    fun reload()
}

/** What only the whole screen knows for the notice line. */
internal class StandbyFacts(val outage: Boolean, val avatarWaited: Boolean, val roomless: Boolean, val hasScene: Boolean)

/**
 * The home screen over the room: the clock, the notice line, the talk card, the widgets with the music, and the phone's
 * notices ([noticeLayer], which lies higher).
 */
internal class StandbyScreen(
    private val activity: Activity, private val geo: ScreenGeometry, glass: CardGlass, fades: Fades, scope: CoroutineScope,
    private val state: StateFlow<MuseRoomsUiState>, private val host: StandbyHost,
) {
    private val look = HomeLook()
    private val drag = HomeDrag()
    private val pageCrashes = PageCrashes()
    private var lastPreviewTime: LocalDateTime? = null

    /** What the cards see of this screen and ask of it. */
    private val home = object : HomeScreen {
        override val state get() = this@StandbyScreen.state.value
        override val callEngaged get() = host.conversing
        override val ringShown get() = host.ringShown
        override val talkLook get() = talkCard.open
        override val clear get() = !host.pageOpen && !pill.holdsWidgets
        override val widgetShown get() = card.shown
        override var lastInteractionMs
            get() = host.lastUsedMs
            set(value) { host.lastUsedMs = value }
        override val pillTrace get() = pill.trace
        override fun leaveTalkLook() = setTalkLook(false)
        override fun updateWidget() = this@StandbyScreen.updateWidget()
        override fun render(st: MuseRoomsUiState) = host.render(st)
        override fun showPlayerInCall() = host.inCall.showPlayer()
        override fun putPlayerAwayInCall() = host.inCall.putPlayerAway()
        override fun postDelayed(what: Runnable, ms: Long) { view.postDelayed(what, ms) }
        override fun removeCallbacks(what: Runnable) { view.removeCallbacks(what) }
    }

    private val chrome = object : HomeChrome {
        override val dragging get() = drag.holds(SystemClock.uptimeMillis())
        override fun move(right: Boolean, full: Boolean) = clock.move(right, full)
        override fun applyClockVisibility() = clock.applyVisibility()
    }

    private val clockHost = object : ClockHost {
        override val widget get() = card.shown
        override val widgetUp get() = card.up
        override val dragging get() = drag.on
        override val talkLook get() = talkCard.open
        override val clockCovered get() = talkCard.open || notices.up || host.ringShown
        // A full-column widget takes the clock's place.
        // Bottom on the call card's bottom edge, so in a call the two line up without the widget moving.
        override fun placeWidget(right: Boolean, full: Boolean) {
            val box = geo.widgetBox(full).let { if (right) it.mirrored(geo.designW) else it }
            card.view.layoutParams = (card.view.layoutParams as FrameLayout.LayoutParams).apply {
                leftMargin = box.x; topMargin = box.y; width = box.w; height = box.h
            }
        }
    }

    private val clock: HomeClock = HomeClock(activity, geo, clockHost)
    private val pill: NoticePill = NoticePill(activity, geo, fades)
    val talkCard = TalkCard(activity, host::talk)

    // The widget card, the music card on it, and what chooses between them. A conversation shows the same.
    private val museWidgets = MuseWidgets(host.widgets, host.scheduled)
    val pages = WidgetPages(activity, scope, geo.paneW, onGone = ::replacePage, onBroken = host.widgets::refresh)
    val nowPlaying = NowPlayingCard(activity, geo.widgetBox(full = false), PlayerMusic(host.music), scope, { host.lastUsedMs }, host::used)
    val music: MusicFront = MusicFront(PlayerMusic(host.music), museWidgets, home, look, nowPlaying, scope, SystemClock::elapsedRealtime)
    private val own = OwnWidgets(activity.cacheDir, { state.value.pinnedNotice }) { activity.getString(it) }
    private val stack = WidgetStack(museWidgets, music::entry, { own.memo()?.let(SideCard::Page) }) { own.howTo()?.let(SideCard::Page) }
    val card: WidgetCard = WidgetCard(activity, glass, pages, nowPlaying,
        onTap = { x -> host.tapped(x * geo.scale) },
        onFlip = { dir -> widgets.flip(dir) },
        onUpChanged = { clock.placeDate(); pill.place(widgetSide()) })
    private val widgets: StandbyWidgets = StandbyWidgets(home, chrome, look, stack, music, card)

    private val notices: PhoneNoticeCards = PhoneNoticeCards(activity, geo, glass,
        onTouched = host::used,
        onDismiss = host.notices::remove,
        onReleased = ::renderNotices,
        onUpChanged = {
            clock.applyVisibility()
            // The scene pans for them, and back after.
            host.render(state.value)
        })
    val noticeLayer get() = notices.layer

    // The room (RoomView) sits behind this; standby only adds the clock and a few quiet controls.
    // Night mode turns on by itself after a while untouched, and settings open from the Muse
    // mark at top left, so the home screen has no buttons.
    val view = FrameLayout(activity).apply {
        clock.addTo(this)
        pill.addTo(this)
        // A widget Muse made sits under the small clock; Muse moves over on the scene to make room.
        geo.widgetBox(full = false).let { place(card.view, it.x, it.y, it.w, it.h) }
        val window = geo.glass
        place(talkCard.view, window.x, window.y, window.w, window.h)
        geo.widgetBox(full = false).let { place(card.dots, it.right + 4, it.y, 12, it.h) }
        clock.addMicTo(this)
    }

    /** The widget on the card now. */
    val widget get() = card.shown
    /** The side Muse makes room at for the notices (true: right), or null when none is up. */
    val noticeSide: Boolean? get() = if (notices.up) clock.right else null
    /** The side the owner looks at (true: right), or null. */
    val side: Boolean? get() = look.side
    val dragged get() = drag.on

    /** Follows the widgets, the music and the phone's notices. */
    fun follow(scope: CoroutineScope) {
        scope.launch { host.widgets.widgets.collect { updateWidget() } }
        scope.launch { host.widgets.shown.collect { onWidgetShown(asked = it != null) } }
        scope.launch { host.notices.shown.collect { renderNotices() } }
        scope.launch { host.notices.icons.collect { renderNotices() } }
        scope.launch { host.music.putAway.collect { music.onPutAway(it) } }
        scope.launch { host.music.stopping.collect { host.render(state.value) } }
        scope.launch { host.music.state.collect { music.onState(it) } }
        scope.launch { host.music.art.collect { nowPlaying.bind() } }
        scope.launch { host.music.queueAsked.collect { music.onQueueAsked(it) } }
        scope.launch { host.music.voicePaused.collect { music.onVoicePaused(it) } }
        scope.launch { host.music.asked.collect { music.onAsked(it) } }
    }

    /** A widget asked for by name ("天気予報を表示して") comes forward over a look chosen earlier. */
    private fun onWidgetShown(asked: Boolean) {
        if (asked && !host.conversing) {
            look.turnAnew(HomeLook.Place.USUAL)
            if (talkCard.open) setTalkLook(false)
        }
        // Asked for last: it takes the player's place.
        if (asked) host.inCall.forgetPlayer()
        updateWidget()
    }

    fun everySecond() {
        updateClockText()
        // The notices sit outside this layout, over the widget column: they move with it.
        clock.drift(listOf(view, notices.layer))
        updateClockInk()
        updateWidget()
        if (card.shown == SideCard.Player || host.inCall.playerShown) nowPlaying.bind()
    }

    fun updateWidget() = widgets.update()

    /** There is a widget to look at on this side now. */
    fun hasWidget(right: Boolean): Boolean {
        val now = System.currentTimeMillis()
        val time = LocalTime.now()
        return (if (right) museWidgets.forSide(true, now, time) else stack.left(now, time)) != null
    }

    /** The owner turns to a side's widgets (true: right), or back to the usual view. */
    fun lookAt(right: Boolean?) {
        when {
            right != null -> look.turn(if (right) HomeLook.Place.RIGHT else HomeLook.Place.LEFT)
            look.place != HomeLook.Place.CENTRE -> look.turn(HomeLook.Place.USUAL)
        }
        updateWidget()
    }

    /** The owner turns to the talk card, or back to Muse in the middle. */
    fun lookAtTalk(on: Boolean) {
        look.turn(if (on) HomeLook.Place.USUAL else HomeLook.Place.CENTRE)
        setTalkLook(on)
        updateWidget()
    }

    /** A swipe brought the scene to rest at [to]: centre, the talk card, or beside a side's widgets. */
    fun snapped(to: Float) {
        val chosen = SwipeLook.at(to)
        look.turnAnew(when (chosen.side) {
            true -> HomeLook.Place.RIGHT
            false -> HomeLook.Place.LEFT
            null -> if (chosen.centre) HomeLook.Place.CENTRE else HomeLook.Place.USUAL
        })
        setTalkLook(chosen.talkCard)
        drag.snapped()
        updateWidget()
    }

    /** While the owner drags the scene, the clock and the widget step aside; they come back once it rests. */
    fun drag(on: Boolean) {
        if (on) drag.begin() else drag.end()
        renderNotices()
        if (on) {
            clock.stepAside()
            // The widget goes away outright once a drag starts; where the scene comes to rest
            // decides what shows next, and it comes in fresh.
            card.slide(false)
            card.dots.visibility = View.GONE
            return
        }
        // In step with the talk card on the other side.
        if (drag.settle(SystemClock.uptimeMillis())) updateWidget()
        // After the slide settles; a side change moves the clock on its own fade.
        view.postDelayed({
            if (drag.on) return@postDelayed
            if (!talkCard.open) clock.comeBack()
            updateWidget()
        }, 520L)
    }

    /** The owner slid Muse left to the talk card: the last conversation, and a tap talks. */
    fun setTalkLook(on: Boolean) {
        if (talkCard.open == on) return
        if (on) talkCard.show(host.lastTalk, state.value.museName.ifBlank { activity.getString(R.string.ring_muse_name) })
        else {
            talkCard.hide()
            // The clock faded out for the talk card; bring it back, or it stays invisible until the next move.
            clock.comeBack()
        }
        clock.applyVisibility()
        host.render(state.value)
    }

    /** The call card came or went. */
    fun ringChanged() {
        clock.applyVisibility()
        updateWidget()
        renderNotices()
    }

    /** Shows [PhoneNotices.shown] where it is allowed. */
    fun renderNotices() = notices.show(if (host.noticesAllowed) host.notices.shown.value else emptyList(), host.notices.icons.value,
        right = clock.right, columnFree = card.shown == null)

    /** The time chosen for a picture shows at once. */
    fun followPreview(st: MuseRoomsUiState) {
        if (st.previewTime == lastPreviewTime) return
        lastPreviewTime = st.previewTime
        updateClockText()
    }

    /** The music steps back for a call of the phone, and comes again once that has settled. */
    fun followPhone(busy: Boolean) {
        if (music.followPhone(busy)) view.postDelayed({ updateWidget(); host.render(state.value) }, MusicHold.SETTLED_MS + 50)
    }

    fun render(st: MuseRoomsUiState, facts: StandbyFacts) {
        val notice = StandbyNotice.of(st, NoticeFacts(
            outage = facts.outage,
            avatarWaited = facts.avatarWaited,
            roomless = facts.roomless,
            talkCard = talkCard.open,
            callCard = host.ringShown,
            wakeUnreadable = host.wakeUnreadable,
            track = music.notice(),
            update = host.newerVersion?.let { activity.getString(R.string.standby_update_available, it) } ?: "",
        )) { activity.getString(it) }
        pill.show(notice, widgetSide(), onTap = { onNoticeTap(notice.tap) }, onHold = host::openWifi)
        clock.setMicOff(st.hardwareMicMuted)
        clock.settle()
        // The empty room is white: deep ink from the first frame, not after the next brightness check.
        if (!facts.hasScene && clock.laidOut && !host.conversing) clock.setInk(dark = true)
    }

    /** A conversation covers the notice line. */
    fun hideNotice() = pill.hide()

    private fun onNoticeTap(tap: StandbyNotice.Tap) {
        // The track on the notice line: its card comes up, to play from the screen.
        if (tap == StandbyNotice.Tap.PLAYER) { music.bring(); updateWidget() } else host.noticeTapped(tap)
    }

    fun updateClockText() = clock.setTime(state.value.previewTime ?: LocalDateTime.now())

    /** The clock's ink follows the room behind it, while it shows. */
    private fun updateClockInk() {
        if (host.conversing || !clock.laidOut || view.visibility != View.VISIBLE) return
        clock.followScene(host.sceneKey) { host.cornerLuma(clock.right) }
    }

    /** Where the widget stands for the notice line: -1 left, 1 right, null for none. */
    private fun widgetSide(): Float? = if (card.up) card.outward() else null

    /** The widget's page is of no use any more: it goes, and loads again in a new one after a moment. */
    private fun replacePage(gone: WebView) {
        val here = card.letGo(gone)
        val call = host.inCall.letGo(gone)
        (gone.parent as? ViewGroup)?.removeView(gone)
        gone.destroy()
        view.postDelayed({
            if (activity.isDestroyed) return@postDelayed
            if (here) card.reload()
            if (call) host.inCall.reload()
        }, pageCrashes.waitMs(SystemClock.elapsedRealtime()))
    }

    fun release() = card.destroy()
}
