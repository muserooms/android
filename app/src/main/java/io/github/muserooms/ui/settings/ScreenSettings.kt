package io.github.muserooms.ui.settings

import android.app.Activity
import io.github.muserooms.R
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.ui.common.SegmentedChoice

/** The screen: what widgets may load, and when Muse goes to sleep. */
internal class ScreenSettings(
    private val activity: Activity, private val widgetHosts: WidgetHostsCard, private val restTime: RestTime, private val host: SettingsHost,
) : SettingsGroup {
    override val title = R.string.settings_section_screen
    override val icon = R.drawable.ic_screen

    private lateinit var autoDimChoice: SegmentedChoice

    override fun addRows(pane: SettingsPane) {
        pane.row(activity.getString(R.string.settings_row_widget_hosts)).option(activity.getString(R.string.settings_action_change)) { widgetHosts.show() }
        // Off or a number of idle minutes before Muse goes to sleep.
        val sleep = pane.row(activity.getString(R.string.settings_row_auto_dim))
        autoDimChoice = sleep.choice(listOf(activity.getString(R.string.settings_auto_sleep_off)) + RestTime.CHOICES.map { activity.getString(R.string.settings_minutes, it) }) { index ->
            restTime.choose(index)
            host.touched()
            autoDimChoice.choose(restTime.index)
        }
    }

    override fun render(st: MuseRoomsUiState) {
        autoDimChoice.choose(restTime.index)
    }
}
