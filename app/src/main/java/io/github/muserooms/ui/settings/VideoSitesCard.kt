package io.github.muserooms.ui.settings

import android.app.Activity
import android.view.View
import io.github.muserooms.R
import io.github.muserooms.ask.ProtectedVideo

/** The sites that may play protected videos from now on; each can be taken back. */
internal class VideoSitesCard(private val activity: Activity, private val cards: MuseCards) {
    fun show() {
        val card = cards.card(640)
        card.text(activity.getString(R.string.settings_row_video_sites), 26, bold = true)
        val sites = ProtectedVideo.always.value.sorted()
        if (sites.isEmpty()) {
            card.text(activity.getString(R.string.dialog_video_sites_none), 19, 0xD9FFFFFF.toInt(), top = 14)
            card.buttons(card.button(activity.getString(R.string.cd_close), true) { card.dialog.dismiss() })
            card.show(cancelable = true)
            return
        }
        val list = CardList(activity, card)
        for (site in sites) {
            val undo = list.pill(activity.getString(R.string.dialog_muse_access_undo))
            val state = list.entry(site, activity.getString(R.string.dialog_muse_access_always), undo, card.s(110))
            undo.setOnClickListener {
                cards.onTouch()
                ProtectedVideo.takeBack(site)
                state?.text = activity.getString(R.string.dialog_muse_access_ask)
                undo.visibility = View.INVISIBLE
            }
        }
        showList(activity, card, list.list, minOf(250, sites.size * 62))
    }
}
