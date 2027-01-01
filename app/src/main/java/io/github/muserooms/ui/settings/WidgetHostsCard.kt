package io.github.muserooms.ui.settings

import android.app.Activity
import android.text.TextUtils
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.LinearLayout
import io.github.muserooms.R
import io.github.muserooms.ui.common.MuseCards
import io.github.muserooms.ui.common.label
import io.github.muserooms.widget.WidgetControls
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** The hosts each widget asked for, each with a switch. */
internal class WidgetHostsCard(private val activity: Activity, private val cards: MuseCards, private val scope: CoroutineScope, private val saved: WidgetControls) {
    fun show() {
        val widgets = saved.widgets.value.filter { it.hosts.requested.isNotEmpty() }
        val card = cards.card(640)
        card.text(activity.getString(R.string.settings_row_widget_hosts), 26, bold = true)
        if (widgets.isEmpty()) {
            card.text(activity.getString(R.string.dialog_widget_hosts_none), 19, 0xD9FFFFFF.toInt(), top = 14)
        } else {
            card.text(activity.getString(R.string.dialog_widget_hosts_list_lead), 17, 0x99FFFFFF.toInt(), top = 10)
            val list = LinearLayout(activity).apply { orientation = LinearLayout.VERTICAL }
            widgets.forEach { w ->
                list.addView(activity.label(w.name, card.s(17), true).apply {
                    gravity = Gravity.START or Gravity.BOTTOM
                    setTextColor(0xFF8FA3CC.toInt())
                }, LinearLayout.LayoutParams(MATCH_PARENT, card.s(36)))
                w.hosts.requested.forEach { h ->
                    val row = LinearLayout(activity).apply { gravity = Gravity.CENTER_VERTICAL }
                    row.addView(activity.label(h, card.s(20)).apply {
                        gravity = Gravity.START or Gravity.CENTER_VERTICAL
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.MIDDLE
                    }, LinearLayout.LayoutParams(0, card.s(56), 1f))
                    val sw = activity.museSwitch(h) { on -> scope.launch(Dispatchers.IO) { saved.decideHosts(w.name, listOf(h), on) } }
                    sw.isChecked = h in w.hosts.reachable
                    row.addView(sw, card.s(90), card.s(56))
                    list.addView(row)
                }
            }
            // A long list scrolls inside the card.
            val scroll = android.widget.ScrollView(activity).apply { addView(list); isVerticalScrollBarEnabled = false }
            card.body.addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = card.s(6) })
            scroll.layoutParams = (scroll.layoutParams as LinearLayout.LayoutParams).apply {
                height = minOf(card.s(250), widgets.sumOf { card.s(36) + it.hosts.requested.size * card.s(56) })
            }
        }
        card.buttons(card.button(activity.getString(R.string.cd_close), true) { card.dialog.dismiss() })
        card.show(cancelable = true)
    }
}
