package io.github.muserooms.ui.settings

import android.app.Activity
import android.text.SpannableStringBuilder
import android.text.style.AbsoluteSizeSpan
import android.text.style.ForegroundColorSpan
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import io.github.muserooms.R
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.talk.quick.QuickActions

/** Whether the owner's quick actions work, and which there are. */
internal class QuickActionSettings(
    private val activity: Activity, private val actions: QuickActions, private val list: QuickActionsCard,
) : SettingsGroup {
    override val title = R.string.settings_section_quick
    override val icon = R.drawable.ic_bolt

    private lateinit var quickSwitch: Switch

    override fun addRows(pane: SettingsPane) {
        quickSwitch = activity.museSwitch(activity.getString(R.string.settings_row_quick)) { actions.setEnabled(it) }
        quickSwitch.isChecked = actions.enabled.value
        // Two lines: the name, and in a few words what it does.
        pane.row(activity.getString(R.string.settings_row_quick)).apply {
            (getChildAt(0) as TextView).apply {
                text = SpannableStringBuilder(activity.getString(R.string.settings_row_quick)).apply {
                    append("\n")
                    val start = length
                    append(activity.getString(R.string.settings_row_quick_hint))
                    setSpan(AbsoluteSizeSpan(16), start, length, 0)
                    setSpan(ForegroundColorSpan(0x99FFFFFF.toInt()), start, length, 0)
                }
                setLineSpacing(4f, 1f)
            }
            layoutParams = (layoutParams as LinearLayout.LayoutParams).apply { height = 88 }
            (getChildAt(0).layoutParams as LinearLayout.LayoutParams).height = 88
            addView(quickSwitch, 90, 60)
        }
        pane.row(activity.getString(R.string.settings_row_quick_list)).option(activity.getString(R.string.settings_action_show)) { list.show() }
    }

    override fun render(st: MuseRoomsUiState) {
        quickSwitch.isChecked = actions.enabled.value
    }
}
