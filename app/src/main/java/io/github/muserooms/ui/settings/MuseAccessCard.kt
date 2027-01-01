package io.github.muserooms.ui.settings

import android.app.Activity
import android.view.View
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.TextView
import io.github.muserooms.R
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.MuseReads
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.phone.PhoneControls
import io.github.muserooms.phone.contacts.ContactList
import io.github.muserooms.phone.recording.CallSummary
import io.github.muserooms.ui.common.MuseCards

/** What of the iPhone Muse may see: each asked about when Muse wants it; "from now on" can be taken back here. */
internal class MuseAccessCard(private val activity: Activity, private val cards: MuseCards, private val phone: PhoneControls) {
    fun show() {
        val card = cards.card(680)
        card.body.setPadding(card.s(36), card.s(22), card.s(36), card.s(20))
        card.text(activity.getString(R.string.settings_row_muse_access), 24, bold = true)
        val cl = CardList(activity, card)
        cl.note(activity.getString(R.string.dialog_muse_access_lead))
        fun access(what: MuseReads, title: Int) {
            val always = what in MuseReadGate.always.value
            val undo = if (always) cl.pill(activity.getString(R.string.dialog_muse_access_undo)) else View(activity)
            val state = cl.entry(activity.getString(title), activity.getString(if (always) R.string.dialog_muse_access_always else R.string.dialog_muse_access_ask),
                undo, if (always) card.s(110) else 0)
            undo.setOnClickListener {
                MuseReadGate.setAlways(what, false)
                state?.text = activity.getString(R.string.dialog_muse_access_ask)
                undo.visibility = View.INVISIBLE
            }
        }
        access(MuseReads.NOTICES, R.string.dialog_muse_access_notices)
        access(MuseReads.CALLS, R.string.dialog_muse_access_calls)
        // Only an Echo Show set up to take the phone's calls has its contacts.
        if (ContactList(activity).allowed) access(MuseReads.CONTACTS, R.string.dialog_muse_access_contacts)
        access(MuseReads.NEARBY, R.string.dialog_muse_access_nearby)
        access(MuseReads.LIGHT, R.string.dialog_muse_access_light)
        if (phone.echo != null) access(MuseReads.RECORDINGS, R.string.dialog_muse_access_recordings)

        cl.heading(activity.getString(R.string.dialog_muse_access_heading_kept))
        // Clearing asks twice, in place: the button itself turns into the question.
        fun kept(title: Int, counted: Int, count: Int, clear: () -> Unit) {
            fun words(n: Int) = activity.resources.getQuantityString(counted, n, n)
            var asked = false
            var state: TextView? = null
            val forget = cl.pill(activity.getString(R.string.dialog_muse_access_forget)).apply { setPadding(card.s(18), 0, card.s(18), 0) }
            fun done() { forget.isEnabled = false; forget.alpha = 0.4f }
            forget.setOnClickListener {
                cards.onTouch()
                if (!asked) {
                    asked = true
                    forget.text = activity.getString(R.string.dialog_muse_access_forget_confirm)
                } else {
                    clear()
                    forget.text = activity.getString(R.string.dialog_muse_access_forgotten)
                    done()
                    state?.text = words(0)
                }
            }
            if (count == 0) done()
            state = cl.entry(activity.getString(title), words(count), forget, WRAP_CONTENT)
        }
        kept(R.string.dialog_muse_access_kept, R.plurals.dialog_muse_access_kept_count, PhoneNotices.logSize(), PhoneNotices::forgetLog)
        if (phone.echo != null) CallSummary.recordings(activity).let { r ->
            kept(R.string.dialog_muse_access_recordings, R.plurals.dialog_muse_access_recordings_count, r.list().size, r::clear)
        }

        showList(activity, card, cl.list, 314)
    }
}
