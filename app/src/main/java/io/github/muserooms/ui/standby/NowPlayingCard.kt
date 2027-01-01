package io.github.muserooms.ui.standby

import android.content.Context
import android.graphics.Color
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import io.github.muserooms.R
import io.github.muserooms.music.MusicModel
import io.github.muserooms.music.MusicState
import io.github.muserooms.screen.Box
import io.github.muserooms.ui.common.TextScroller
import io.github.muserooms.ui.common.label
import io.github.muserooms.ui.common.roundedBg
import io.github.muserooms.ui.common.roundedOutline
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * The now-playing card, laid out in [box] (design units): cover art (or a plain note) with the
 * title, artist and time beside it, a thin progress line, and previous, play/pause and next.
 */
internal class NowPlayingCard(
    private val context: Context,
    private val box: Box,
    private val music: MusicSource,
    private val scope: CoroutineScope,
    /** When the owner last used the screen (elapsedRealtime). */
    private val lastInteractionMs: () -> Long,
    private val onTouched: () -> Unit,
) : MusicPage {
    private val buttonsY = box.h - 18 - BUTTON_H
    /** Where the row of buttons begins, with a little room above it. */
    val buttonsTop = buttonsY - 10
    // The bar sits midway: the same gap above it (to the art or the list) as below it (to the buttons).
    private val barY = buttonsY - BAR_GAP - BAR_H
    private val contentBottom = barY - BAR_GAP
    /** How many playlist rows fit on the card, ending where the art ends. */
    private val queueRows = (contentBottom - (PAD - 8)) / QueueList.ROW_H

    private val scrollers = HashMap<TextView, TextScroller>()
    private val artNote = context.label("\u266A", artSize() * 2 / 5).apply {
        background = roundedBg(0x33FFFFFF, 14f)
        setTextColor(0xCCFFFFFF.toInt())
    }
    private val art = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        clipToOutline = true
        outlineProvider = roundedOutline(14f)
        visibility = View.GONE
    }
    private val title = line(26, true, Color.WHITE)
    private val artist = line(20, false, 0xE6FFFFFF.toInt())
    private val detail = line(16, false, 0xB3FFFFFF.toInt())
    /** The track's art, title, artist and time; hidden while the playlist shows in their place. */
    private val infoViews: List<View> = listOf(art, artNote, title, artist, detail)
    private val queue = QueueList(context, queueRows) { index ->
        onTouched()
        // A binder call to the Bluetooth app: off the main thread.
        scope.launch(Dispatchers.IO) { runCatching { music.playItem(index) } }
    }
    private val queueButton = ImageView(context).apply {
        setImageResource(R.drawable.ic_np_queue)
        contentDescription = context.getString(R.string.np_queue)
        scaleType = ImageView.ScaleType.FIT_CENTER
        setPadding(10, 10, 10, 10)
        setOnClickListener {
            onTouched()
            toggleQueue()
        }
    }
    private val elapsed = time(Gravity.START)
    private val length = time(Gravity.END)
    private val track = View(context).apply { background = roundedBg(0x40FFFFFF, 3f) }
    private val progress = View(context).apply { background = roundedBg(Color.WHITE, 3f); pivotX = 0f }
    private val play = button(R.drawable.ic_np_play, R.string.np_play, BUTTON_H) { music.togglePlay() }.apply {
        background = roundedBg(0x33FFFFFF, BUTTON_H / 2f)
    }

    override var queueShown = false
    private var titleAt = 0L

    val view = FrameLayout(context).apply {
        visibility = View.GONE
        elevation = 2f
        // Over the card's frosted glass and tint, about as dark as the memo page on the same glass.
        setBackgroundColor(0x33141C30)
    }

    init {
        placeInfo()
        placeQueue()
        placeBar()
        placeButtons()
    }

    private fun at(v: View, x: Int, y: Int, w: Int, h: Int) =
        view.addView(v, FrameLayout.LayoutParams(w, h).apply { leftMargin = x; topMargin = y })

    // The art fills the room above: its top margin matches the left one, and it ends the same gap
    // above the bar as the buttons are below it.
    private fun artSize() = (contentBottom - PAD).coerceAtMost(box.w * 2 / 5).coerceAtLeast(40)

    // One line each; words too long for it glide to the end and fade back (TextScroller).
    private fun line(size: Int, bold: Boolean, color: Int) = context.label("", size, bold).apply {
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        setTextColor(color)
        scrollers[this] = TextScroller(this)
    }

    private fun time(gravity: Int) = context.label("", 14).apply {
        this.gravity = gravity or Gravity.CENTER_VERTICAL
        maxLines = 1
        setTextColor(0xB3FFFFFF.toInt())
    }

    private fun button(icon: Int, label: Int, size: Int, action: () -> Unit) = ImageView(context).apply {
        setImageResource(icon)
        contentDescription = context.getString(label)
        scaleType = ImageView.ScaleType.FIT_CENTER
        val inset = size / 5
        setPadding(inset, inset, inset, inset)
        setOnClickListener {
            onTouched()
            // Binder calls to the Bluetooth app: off the main thread.
            scope.launch(Dispatchers.IO) { runCatching(action) }
        }
    }

    private fun placeInfo() {
        val size = artSize()
        at(artNote, PAD, PAD, size, size)
        at(art, PAD, PAD, size, size)
        val textX = PAD + size + 18
        val textW = box.w - textX - PAD
        // Title, artist and source, centred on the art.
        val blockTop = PAD + ((size - 102) / 2).coerceAtLeast(0)
        at(title, textX, blockTop, textW, 38)
        at(artist, textX, blockTop + 44, textW, 30)
        at(detail, textX, blockTop + 78, textW, 24)
    }

    private fun placeQueue() {
        val listY = contentBottom - queueRows * QueueList.ROW_H
        at(queue.list, PAD - 8, listY, box.w - 2 * PAD + 16, queueRows * QueueList.ROW_H)
        at(queue.empty, PAD, listY, box.w - 2 * PAD, queueRows * QueueList.ROW_H)
    }

    /** Elapsed time left of the bar, the track's length right of it. */
    private fun placeBar() {
        val timeW = 46
        at(elapsed, PAD, barY + 3 - 12, timeW, 24)
        at(length, box.w - PAD - timeW, barY + 3 - 12, timeW, 24)
        val barX = PAD + timeW + 2
        val barW = box.w - 2 * barX
        at(track, barX, barY, barW, BAR_H)
        at(progress, barX, barY, barW, BAR_H)
    }

    private fun placeButtons() {
        val small = 56
        val gap = 28
        val mid = box.w / 2
        at(button(R.drawable.ic_np_previous, R.string.np_previous, small) { music.previous() },
            mid - BUTTON_H / 2 - gap - small, buttonsY + (BUTTON_H - small) / 2, small, small)
        at(play, mid - BUTTON_H / 2, buttonsY, BUTTON_H, BUTTON_H)
        at(button(R.drawable.ic_np_next, R.string.np_next, small) { music.next() },
            mid + BUTTON_H / 2 + gap, buttonsY + (BUTTON_H - small) / 2, small, small)
        // Up next sits in the same row at its right end: smaller than the other buttons, a secondary control.
        val queueSize = 44
        at(queueButton, box.w - PAD - queueSize + 6, buttonsY + (BUTTON_H - queueSize) / 2, queueSize, queueSize)
    }

    /** Up next and the track's details trade places with a quick fade. */
    private fun toggleQueue() {
        val upper = infoViews + queue.list + queue.empty
        val leaving = upper.filter { it.visibility == View.VISIBLE }
        leaving.forEach { it.animate().alpha(0f).setDuration(FADE_OUT_MS).start() }
        view.postDelayed({
            queueShown = !queueShown
            bind()
            val coming = upper.filter { it.visibility == View.VISIBLE }
            leaving.filter { it !in coming }.forEach { it.animate().cancel(); it.alpha = 1f }
            coming.forEach { it.animate().cancel(); it.alpha = 0f; it.animate().alpha(1f).setDuration(FADE_IN_MS).start() }
        }, FADE_OUT_MS)
    }

    /** New words start from the beginning, once laid out. */
    private fun TextView.restartScroll() = post { scrollers[this]?.restart() }

    /** Fills the now-playing card from the phone's music; a second's tick moves its time on. */
    override fun bind() {
        val s = music.state
        val now = SystemClock.elapsedRealtime()
        if (queueShown && now - lastInteractionMs() > SIDE_LOOK_MS) queueShown = false
        bindQueue(s)
        // Between tracks the phone may send no title for a moment: keep the last one meanwhile.
        s.title?.takeIf { it.isNotBlank() }?.let { titleAt = now }
        val playing = s.playback == "playing" || s.playback == "buffering"
        val name = s.title?.takeIf { it.isNotBlank() }
            ?: title.text.toString().takeIf { s.active && it.isNotEmpty() && now - titleAt < TITLE_GAP_MS }
            ?: if (playing) context.getString(R.string.np_untitled) else null
        // With no track there are no words, only the note in the place of the art. The phone tells of a position even then.
        val idle = name == null
        bindWords(s, name)
        bindTime(s, idle, now)
        val icon = if (playing) R.drawable.ic_np_pause else R.drawable.ic_np_play
        if (play.tag != icon) {
            play.tag = icon
            play.setImageResource(icon)
            play.contentDescription = context.getString(if (playing) R.string.np_pause else R.string.np_play)
        }
        val cover = music.art
        if (art.drawable.let { (it as? android.graphics.drawable.BitmapDrawable)?.bitmap } !== cover) art.setImageBitmap(cover)
        art.visibility = if (queueShown) View.INVISIBLE else if (cover != null) View.VISIBLE else View.GONE
        artNote.visibility = if (queueShown) View.INVISIBLE else if (cover != null) View.GONE else View.VISIBLE
    }

    private fun bindWords(s: MusicState, name: String?) {
        val idle = name == null
        val words = name.orEmpty()
        if (title.text.toString() != words) { title.text = words; title.restartScroll() }
        // Up next needs the playing track in the phone's queue: an iPhone may send another playlist
        // than the one playing. Without it, no button.
        val hasQueue = MusicModel.currentIndex(s.queue, s.activeQueueId, s.title, s.artist) != null
        if (!hasQueue) queueShown = false
        queueButton.visibility = if (hasQueue) View.VISIBLE else View.GONE
        val by = (s.artist ?: s.album).takeUnless { idle }
        if (artist.text.toString() != by.orEmpty()) { artist.text = by.orEmpty(); artist.restartScroll() }
        if (!queueShown) artist.visibility = if (by.isNullOrBlank()) View.INVISIBLE else View.VISIBLE
        // Setting the same text again would restart the scrolling every second.
        val device = if (idle) "" else s.device.orEmpty()
        if (detail.text.toString() != device) { detail.text = device; detail.restartScroll() }
        // Lines with nothing to say leave no gap: the others close up around the middle of the art.
        val closeUp = if (by.isNullOrBlank()) 17f else 0f
        title.translationY = closeUp
        detail.translationY = -closeUp
    }

    private fun bindTime(s: MusicState, idle: Boolean, now: Long) {
        val pos = if (idle) null else MusicModel.position(s, now)
        val dur = s.durationMs?.takeIf { it > 0L }
        val known = pos != null && dur != null
        track.visibility = if (known) View.VISIBLE else View.INVISIBLE
        progress.visibility = track.visibility
        if (known) progress.scaleX = (pos!!.toFloat() / dur!!).coerceIn(0f, 1f)
        elapsed.text = pos?.let { MusicModel.clock(it) }.orEmpty()
        length.text = dur?.takeIf { known }?.let { MusicModel.clock(it) }.orEmpty()
    }

    /** Shows the playlist or the track's details, and fills the playlist rows that fit. */
    private fun bindQueue(s: MusicState) {
        val shown = queueShown
        queueButton.background = if (shown) roundedBg(0x33FFFFFF, 22f) else null
        infoViews.forEach { v ->
            // Art and its placeholder are chosen in bind; here they are only hidden.
            if (shown) v.visibility = View.INVISIBLE else if (v !== art && v !== artNote) v.visibility = View.VISIBLE
        }
        if (!shown) {
            queue.hide()
            artist.visibility = if ((s.artist ?: s.album).isNullOrBlank()) View.INVISIBLE else View.VISIBLE
            return
        }
        queue.show(s)
    }

    private companion object {
        const val PAD = 24
        const val BUTTON_H = 64
        const val BAR_GAP = 22
        const val BAR_H = 6
        const val FADE_OUT_MS = 140L
        const val FADE_IN_MS = 220L
        /** How long the card keeps the last title while the phone sends none (between tracks). */
        const val TITLE_GAP_MS = 3_000L
    }
}
