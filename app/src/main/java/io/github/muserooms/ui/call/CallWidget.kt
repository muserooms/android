package io.github.muserooms.ui.call

import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.animation.AccelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.webkit.WebView
import android.widget.FrameLayout
import android.widget.ImageView
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.ui.common.CARD_RADIUS
import io.github.muserooms.ui.common.Fades
import io.github.muserooms.ui.common.WIDGET_GLASS_TINT
import io.github.muserooms.ui.glass.CardGlass
import io.github.muserooms.ui.standby.MusicFront
import io.github.muserooms.ui.standby.NowPlayingCard
import io.github.muserooms.ui.standby.SideCard
import io.github.muserooms.ui.standby.WidgetCard
import io.github.muserooms.ui.standby.WidgetInCall
import io.github.muserooms.ui.standby.WidgetPages
import io.github.muserooms.widget.Widget
import io.github.muserooms.widget.WidgetControls

private const val CALL_MUSIC_CARD_MS = 8_000L
/** After a touch on it: time to read the playlist or press again. */
private const val CALL_MUSIC_TOUCHED_MS = 20_000L

/** The widget due beside a conversation: the [music] card if asked for, else the one [shown] by name, unless it was [dismissed]. */
internal fun widgetInCall(inCall: Boolean, music: SideCard?, shown: String?, all: List<Widget>, dismissed: String?): SideCard? =
    (music ?: if (!inCall || shown == null) null else all.firstOrNull { it.name == shown }?.let(SideCard::Page))
        ?.takeIf { it.name != dismissed }

/**
 * In a call, a widget Muse shows takes the left pane, the twin of the conversation card; so does the
 * player for a moment. [conversing]: the conversation is in view. [onRoomDimmed]: the
 * room behind has just stepped back.
 */
internal class CallWidget(
    context: Context,
    private val geo: ScreenGeometry,
    glass: CardGlass,
    private val fades: Fades,
    private val pages: WidgetPages,
    private val standbyCard: WidgetCard,
    private val nowPlaying: NowPlayingCard,
    private val music: MusicFront,
    private val widgets: WidgetControls,
    private val conversing: () -> Boolean,
    private val onRoomDimmed: () -> Unit,
) : WidgetInCall {
    /** With a widget beside the captions, the room behind steps back (under the cards, in the root). */
    val scrim = View(context).apply {
        visibility = View.GONE
        setBackgroundColor(0x80000000.toInt())
    }
    var shown: SideCard? = null
        private set
    /** The widget the owner tapped away in this call; it stays away until it is asked for again or the call ends. */
    private var dismissed: String? = null
    private var web: WebView? = null
    /** Set when Muse plays or changes the music during this call. */
    private var musicAsked = false
    private val musicAway = Runnable { putPlayerAway() }

    /** The player is what shows beside the conversation. */
    override val playerShown get() = shown == SideCard.Player

    // A page takes no touches: a tap anywhere on it closes it for the rest of the call. The player's
    // buttons work as on the home screen; a tap beside them closes it, but not one in their row,
    // which is a button just missed.
    val view: FrameLayout = object : FrameLayout(context) {
        var missedButton = false
        override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
                missedButton = playerShown && ev.y >= nowPlaying.buttonsTop
                if (playerShown) scheduleMusicAway(CALL_MUSIC_TOUCHED_MS)
            }
            return super.dispatchTouchEvent(ev)
        }
        override fun onInterceptTouchEvent(ev: MotionEvent) = !playerShown
        override fun performClick() = missedButton || super.performClick()
    }.apply {
        setOnClickListener { dismiss() }
        visibility = View.GONE
        glass.frost(this, CARD_RADIUS, WIDGET_GLASS_TINT)
    }
    private val ground = GlassOnWhite(view, ON_WHITE)
    private val image = ImageView(context).apply { scaleType = ImageView.ScaleType.CENTER_CROP }

    init {
        view.addView(image, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }

    /** The white of a conversation with video is behind, not the room. */
    fun standOnWhite(on: Boolean) { ground.on = on }

    fun refresh() = update(conversing())

    /** The player was asked for in a conversation: beside it, also when it had been tapped away. */
    override fun showPlayer() {
        musicAsked = true
        dismissed = null
        scheduleMusicAway()
        refresh()
    }

    override fun putPlayerAway() {
        view.removeCallbacks(musicAway)
        musicAsked = false
        refresh()
    }

    /** A widget was asked for last: it takes the player's place. */
    override fun forgetPlayer() { musicAsked = false }

    /** Whether [gone] was the page here; it is of no use any more ([reload] makes a new one). */
    override fun letGo(gone: WebView): Boolean = (gone === web).also { if (it) web = null }

    override fun reload() {
        if (web == null) (shown as? SideCard.Page)?.widget?.takeIf { it.html }?.let { web = pages.bind(view, image, null, it) }
    }

    fun destroy() {
        web?.destroy()
        web = null
    }

    fun update(inCall: Boolean) {
        // The one flipped to in the stack, if any, so a call does not jump back to another widget.
        if (!inCall) { dismissed = null; musicAsked = false }
        // In a call only what Muse shows there (widget.show, or a widget it saves during the call),
        // not the scheduled ones or the memo: those belong to the home screen. The music card shows
        // once Muse plays or changes the music in the call, or shows the player. Its time to be at the
        // front of the home screen does not count here.
        val asked = widgets.shown.value?.takeIf { System.currentTimeMillis() < it.until }
        if (asked?.asked == true && asked.name == dismissed) dismissed = null
        val player = if (inCall && musicAsked && !music.hidden) music.entry(front = false) else null
        val due = widgetInCall(inCall, player, asked?.name, widgets.widgets.value, dismissed)
        if (if (due == null) shown == null else due.same(shown)) return
        if ((due != null) != (shown != null)) dimRoom(due != null)
        shown = due
        if (due != null) bring(due) else takeAway()
    }

    private fun bring(due: SideCard) {
        // Where and how big it is on standby, so it neither moves nor reflows as a call opens.
        val box = geo.widgetBox(due.full)
        view.layoutParams = (view.layoutParams as FrameLayout.LayoutParams).apply {
            width = box.w; height = box.h
            leftMargin = box.x
            topMargin = box.y
        }
        when (due) {
            is SideCard.Page -> {
                movePlayer(standbyCard.view)
                web = pages.bind(view, image, web, due.widget)
            }
            SideCard.Player -> {
                // The same card as on standby, moved into the call's slot while it shows there.
                web?.let { it.loadUrl("about:blank"); it.visibility = View.GONE }
                image.setImageDrawable(null)
                movePlayer(view)
                nowPlaying.bind()
            }
        }
        slide(true, box.x + box.w)
        if (due == SideCard.Player) scheduleMusicAway()
    }

    private fun takeAway() {
        slide(false, view.left + view.width)
        view.postDelayed({
            if (shown == null) {
                movePlayer(standbyCard.view)
                web?.let { view.removeView(it); it.destroy() }
                web = null
                image.setImageDrawable(null)
            }
        }, 420L)
    }

    private fun dismiss() {
        val w = shown ?: return
        dismissed = w.name
        if (w == SideCard.Player) music.endCallTime()
        if (widgets.shown.value?.name == w.name) widgets.hideShown()
        update(true)
    }

    /** Two panels side by side: the mark steps away and the room dims. */
    private fun dimRoom(on: Boolean) {
        fades.fade(scrim, on, ms = 520L)
        if (on) onRoomDimmed()
    }

    /**
     * The music card in a call is a brief look: it slides away after [CALL_MUSIC_CARD_MS], or the time
     * Muse gave. In use it stays at least [atLeast] from the last touch.
     */
    private fun scheduleMusicAway(atLeast: Long = 0L) {
        view.removeCallbacks(musicAway)
        view.postDelayed(musicAway, (music.askedMs ?: CALL_MUSIC_CARD_MS).coerceAtLeast(atLeast))
    }

    /** It slides in from the left edge and slides back out to it; [travel] is how far. */
    private fun slide(show: Boolean, travel: Int) {
        if (fades.settled(view, show)) return
        fades.mark(view, show)
        view.animate().cancel()
        if (show) {
            if (view.visibility != View.VISIBLE) {
                view.translationX = -travel.toFloat()
                view.alpha = 1f
                view.visibility = View.VISIBLE
            }
            view.animate().translationX(0f).setDuration(460L)
                .setInterpolator(DecelerateInterpolator(1.8f)).withEndAction(null).start()
        } else if (view.visibility == View.VISIBLE) {
            view.animate().translationX(-travel.toFloat()).setDuration(300L)
                .setInterpolator(AccelerateInterpolator(1.6f))
                .withEndAction { view.visibility = View.GONE; view.translationX = 0f }.start()
        }
    }

    /** Puts the now-playing card in [parent]: the standby widget card, or this one. */
    private fun movePlayer(parent: FrameLayout) {
        val card = nowPlaying.view
        if (card.parent === parent) return
        (card.parent as? ViewGroup)?.removeView(card)
        parent.addView(card, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        card.visibility = if (parent === view || standbyCard.shown == SideCard.Player) View.VISIBLE else View.GONE
    }

    companion object {
        /** Under [WIDGET_GLASS_TINT] it gives the colour the conversation's window has on white: a widget's light words stay readable. */
        const val ON_WHITE = 0xFF9799A4.toInt()
    }
}
