package io.github.muserooms.ui.settings

import android.app.Activity
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import android.widget.TextView
import io.github.muserooms.R
import io.github.muserooms.ui.common.MuseCard
import io.github.muserooms.ui.common.MuseCards
import io.github.muserooms.ui.common.label
import io.github.muserooms.ui.common.mint
import io.github.muserooms.voice.VoiceEnrollment
import io.github.muserooms.wake.VoiceRecorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Leads someone through saying the wake word a number of times. */
internal class VoiceCard(private val activity: Activity, private val cards: MuseCards, private val scope: CoroutineScope) {
    private var card: MuseCard? = null
    private lateinit var phrase: TextView
    private lateinit var lead: TextView
    private lateinit var count: TextView
    private lateinit var hint: TextView

    fun follow(session: VoiceEnrollment.Session?) {
        if (session == null) { card?.dialog?.dismiss(); return }
        cards.onTouch()
        if (card == null) open()
        phrase.text = activity.getString(R.string.voice_phrase, session.phrase)
        val near = session.place == VoiceEnrollment.Place.NEAR
        lead.text = activity.getString(if (session.varied) { if (near) R.string.voice_varied else R.string.voice_varied_across } else if (near) R.string.voice_near else R.string.voice_across)
        count.text = activity.getString(R.string.voice_count, session.done, session.needed)
        hint.text = activity.getString(if (session.finished) R.string.voice_done else when (session.hint) {
            VoiceEnrollment.Hint.SAY_IT -> R.string.voice_say_it
            VoiceEnrollment.Hint.HEARD -> if (session.changed) R.string.voice_heard_next else R.string.voice_heard
            VoiceEnrollment.Hint.SHORT -> R.string.voice_short
            VoiceEnrollment.Hint.LONG -> R.string.voice_long
            VoiceEnrollment.Hint.TOO_LOUD -> R.string.voice_too_loud
        })
        val good = session.finished || session.hint == VoiceEnrollment.Hint.HEARD
        hint.setTextColor(if (good) mint else 0xD9FFFFFF.toInt())
        if (session.finished) scope.launch { delay(2_500); if (VoiceRecorder.enrollment.session.value == session) VoiceRecorder.enrollment.end() }
    }

    private fun open() {
        val c = cards.card(680)
        card = c
        c.text(activity.getString(R.string.voice_title), 22, 0xB3FFFFFF.toInt(), bold = true)
        phrase = c.text("", 34, bold = true, top = 14)
        lead = c.text("", 20, 0xD9FFFFFF.toInt(), top = 10)
        val row = LinearLayout(activity).apply { gravity = Gravity.CENTER_VERTICAL }
        count = activity.label("", c.s(26), true)
        hint = activity.label("", c.s(20)).apply { gravity = Gravity.START }
        row.addView(count, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT))
        row.addView(hint, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { marginStart = c.s(20) })
        c.body.addView(row, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = c.s(20) })
        c.buttons(c.button(activity.getString(R.string.dialog_cancel), false) { c.dialog.dismiss() })
        // However the card goes, the recording ends with it.
        c.dialog.setOnDismissListener { card = null; VoiceRecorder.enrollment.end() }
        c.show(cancelable = false)
    }
}
