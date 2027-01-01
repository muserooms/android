package io.github.muserooms.ui.settings

import android.app.Activity
import android.graphics.Bitmap
import android.view.View
import android.widget.FrameLayout
import io.github.muserooms.R
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.ui.common.MuseCards
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** An app's icon, drawn as on its notices. */
internal interface AppBadges {
    fun badge(app: String, name: String, icon: Bitmap?, letterSize: Int, radius: Float): FrameLayout
    /** Puts [icon] on [badge], if it has none yet. */
    fun fill(badge: FrameLayout, icon: Bitmap)
}

/**
 * The iPhone's notifications, laid out as the quick actions are: headed groups in one list that
 * scrolls with the fade and chevron, and the close button below.
 */
internal class PhoneNoticesCard(
    private val activity: Activity, private val cards: MuseCards, private val scope: CoroutineScope, private val badges: AppBadges,
) {
    fun show() {
        val card = cards.card(680)
        card.body.setPadding(card.s(36), card.s(22), card.s(36), card.s(20))
        card.text(activity.getString(R.string.settings_row_phone_notices), 24, bold = true)
        val cl = CardList(activity, card)
        val list = cl.list
        fun heading(text: String) = cl.heading(text)
        fun note(text: String) = cl.note(text)
        fun entry(title: String, detail: String, trailing: View, trailingW: Int, leading: View? = null) =
            cl.entry(title, detail, trailing, trailingW, leading)
        val apps = PhoneNotices.apps.value
        val appRows = mutableListOf<View>()

        heading(activity.getString(R.string.dialog_phone_notices_heading_show))
        val allSwitch = activity.museSwitch(activity.getString(R.string.dialog_phone_notices_all)) { on ->
            PhoneNotices.setEnabled(on)
            appRows.forEach { it.alpha = if (on) 1f else 0.4f }
        }
        allSwitch.isChecked = PhoneNotices.enabled.value
        entry(activity.getString(R.string.dialog_phone_notices_all), "", allSwitch, card.s(90))

        heading(activity.getString(R.string.dialog_phone_notices_heading_apps))
        if (apps.isEmpty()) {
            // The hint about sharing only until the iPhone has shared once.
            note(activity.getString(if (PhoneNotices.everShared()) R.string.dialog_phone_notices_none_yet else R.string.dialog_phone_notices_none))
        } else {
            note(activity.getString(R.string.dialog_phone_notices_lead))
            val icons = PhoneNotices.icons.value
            val shown = mutableMapOf<String, FrameLayout>()
            apps.forEach { app ->
                val sw = activity.museSwitch(app.name) { on -> PhoneNotices.setAppOn(app.id, on) }
                sw.isChecked = app.on
                val badge = badges.badge(app.id, app.name, icons[app.id], 18, card.s(8).toFloat())
                shown[app.id] = badge
                entry(app.name, "", sw, card.s(90), badge)
                appRows += list.getChildAt(list.childCount - 1)
            }
            // Icons that arrive while the list is open take their place.
            val watch = scope.launch {
                PhoneNotices.icons.collect { got ->
                    shown.forEach { (id, b) ->
                        val bmp = got[id] ?: return@forEach
                        badges.fill(b, bmp)
                    }
                }
            }
            card.dialog.setOnDismissListener { watch.cancel() }
            PhoneNotices.loadIcons(apps.map { it.id })
            appRows.forEach { it.alpha = if (allSwitch.isChecked) 1f else 0.4f }
        }

        showList(activity, card, list, 314)
    }
}
