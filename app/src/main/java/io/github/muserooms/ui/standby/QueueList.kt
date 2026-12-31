package io.github.muserooms.ui.standby

import android.animation.ValueAnimator
import android.content.Context
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import io.github.muserooms.R
import io.github.muserooms.music.MusicModel
import io.github.muserooms.music.MusicState
import io.github.muserooms.music.QueueEntry
import io.github.muserooms.ui.common.label

/** The playlist on the now-playing card: up next only, as many rows as fit ([fits]); nothing scrolls. */
internal class QueueList(private val context: Context, private val fits: Int, private val onPick: (Int) -> Unit) {
    val list = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        visibility = View.GONE
    }
    /** Says that nothing follows, in the place of the rows. */
    val empty: TextView = context.label(context.getString(R.string.np_queue_empty), 18).apply {
        gravity = Gravity.START or Gravity.CENTER_VERTICAL
        setTextColor(0xB3FFFFFF.toInt())
        maxLines = 3
        visibility = View.GONE
    }
    /** What the playlist rows show now, so they are rebuilt only when it changes. */
    private var key = ""
    /** The track the rows were built around, so a step to the next or previous one can glide. */
    private var currentRow: Int? = null
    private var glide: ValueAnimator? = null

    fun hide() {
        list.visibility = View.GONE
        empty.visibility = View.GONE
        // Opened again later, the list is built afresh without a glide.
        key = ""
        currentRow = null
    }

    fun show(s: MusicState) {
        val queue = s.queue
        val current = MusicModel.currentIndex(queue, s.activeQueueId, s.title, s.artist)
        val slots = MusicModel.queueWindow(queue.size, current, fits)
        // Up next only; at the end of the playlist, a line says nothing follows.
        val nothingNext = slots.all { it == null }
        empty.text = context.getString(if (queue.isEmpty()) R.string.np_queue_empty else R.string.np_queue_end)
        empty.visibility = if (nothingNext) View.VISIBLE else View.GONE
        list.visibility = if (nothingNext) View.GONE else View.VISIBLE
        val newKey = slots.joinToString("|") { i -> if (i == null) "-" else "${queue[i].title}\u0000${queue[i].artist}" } + "#$current"
        if (newKey == key) return
        // A step to the next or previous track glides the list one row; anything else redraws it.
        val before = currentRow
        val step = if (key.isNotEmpty() && before != null && current != null) current - before else 0
        key = newKey
        currentRow = current
        glide?.cancel()
        list.removeAllViews()
        for (i in queueRows(slots, step, current, queue.size, fits)) list.addView(row(queue, i),
            LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, ROW_H))
        if (step == 1 || step == -1) glideOne(step)
    }

    private fun glideOne(step: Int) {
        val from = if (step == 1) 0f else -ROW_H.toFloat()
        val to = if (step == 1) -ROW_H.toFloat() else 0f
        fun place(y: Float) { for (c in 0 until list.childCount) list.getChildAt(c).translationY = y }
        place(from)
        glide = ValueAnimator.ofFloat(from, to).apply {
            duration = 360L
            interpolator = android.view.animation.DecelerateInterpolator(1.6f)
            addUpdateListener { place(it.animatedValue as Float) }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    // Drop the row that slid out; the rest sit in place.
                    if (list.childCount > fits) list.removeViewAt(if (step == 1) 0 else list.childCount - 1)
                    place(0f)
                    glide = null
                }
            })
            start()
        }
    }

    /** One playlist row: the title with the artist dimmed; null is an empty row. */
    private fun row(queue: List<QueueEntry>, i: Int?): View {
        if (i == null) return View(context)
        val e = queue[i]
        val text = android.text.SpannableStringBuilder(e.title)
        e.artist?.takeIf { it.isNotBlank() }?.let { a ->
            val start = text.length
            text.append("  ").append(a)
            text.setSpan(android.text.style.ForegroundColorSpan(0x99FFFFFF.toInt()), start, text.length, 0)
        }
        return context.label("", 18).apply {
            this.text = text
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(12, 0, 12, 0)
            setOnClickListener { onPick(i + 1) }
        }
    }

    companion object {
        /** One playlist row, in design units. */
        const val ROW_H = 32
    }
}

/** The rows to build for [slots]: with a [step] to the next or previous track, the row that leaves comes along. */
internal fun queueRows(slots: List<Int?>, step: Int, current: Int?, size: Int, fits: Int): List<Int?> {
    fun slot(i: Int) = i.takeIf { it in 0 until size }
    return when (step) {
        // The track now playing was the top row: it comes along and slides out above.
        1 -> listOf(current?.let { slot(it) }) + slots
        // Going back, the row leaving at the bottom comes along and slides out below.
        -1 -> slots + listOf(current?.let { slot(it + 1 + fits) })
        else -> slots
    }
}
