package io.github.muserooms.ui.settings

import android.app.Activity
import android.view.View
import android.widget.TextView
import io.github.muserooms.R
import io.github.muserooms.ask.OwnerPin
import io.github.muserooms.kiosk.Kiosk
import io.github.muserooms.state.MuseRoomsUiState

/** The device itself: its PIN, newer versions of the app, and Android's own settings. */
internal class DeviceSettings(
    private val activity: Activity, private val owner: OwnerGate, private val pin: OwnerPin, private val updates: UpdateRows, private val host: SettingsHost,
) : SettingsGroup {
    override val title = R.string.settings_section_device
    override val icon = R.drawable.ic_gear

    private lateinit var pinStatus: TextView
    private lateinit var pinButton: TextView
    private lateinit var pinClearButton: TextView
    /** The first row about newer versions. */
    lateinit var updateRow: View
        private set

    override fun addRows(pane: SettingsPane) {
        val pinRow = pane.row(activity.getString(R.string.settings_row_pin))
        pinStatus = pinRow.status()
        pinButton = pinRow.option(activity.getString(R.string.settings_action_change)) { owner.setNewPin() }
        pinClearButton = pinRow.option(activity.getString(R.string.settings_action_pin_clear)) {
            pin.clear()
            renderPin()
        }
        updateRow = updates.addTo(pane)
        pane.row(activity.getString(R.string.settings_action_system_settings)).option(activity.getString(R.string.settings_action_open)) {
            host.close()
            Kiosk.openSystemSettings(activity)
        }
    }

    override fun render(st: MuseRoomsUiState) {
        updates.render()
        renderPin()
    }

    private fun renderPin() {
        val pinSet = pin.isSet
        pinStatus.text = activity.getString(if (pinSet) R.string.settings_pin_set else R.string.settings_pin_unset)
        pinStatus.setTextColor(if (pinSet) 0xFFB4C1DF.toInt() else 0xFFFFB4A8.toInt())
        pinButton.text = activity.getString(if (pinSet) R.string.settings_action_change else R.string.settings_action_pin_set)
        pinClearButton.visibility = if (pinSet) View.VISIBLE else View.GONE
    }
}
