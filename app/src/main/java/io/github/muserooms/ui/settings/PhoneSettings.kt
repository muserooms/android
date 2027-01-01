package io.github.muserooms.ui.settings

import android.app.Activity
import android.widget.Switch
import android.widget.TextView
import io.github.muserooms.R
import io.github.muserooms.sensor.Sensors
import io.github.muserooms.service.ScreenControls
import io.github.muserooms.state.MuseRoomsUiState

/** The owner's phone: which it is, when it is needed, and what of it Muse and this screen may use. */
internal class PhoneSettings(
    private val activity: Activity, private val app: ScreenControls, private val pickers: SettingsPickers, private val host: SettingsHost,
    private val phoneNotices: PhoneNoticesCard, private val museAccess: MuseAccessCard,
) : SettingsGroup {
    override val title = R.string.settings_section_phone
    override val icon = R.drawable.ic_smartphone

    private lateinit var phoneButton: TextView
    private lateinit var phoneAutoSwitch: Switch
    private lateinit var phoneRequiredSwitch: Switch
    private lateinit var recordCallsSwitch: Switch
    private lateinit var sensorLogSwitch: Switch

    override fun addRows(pane: SettingsPane) {
        phoneButton = pane.row(activity.getString(R.string.settings_row_phone)).picker { pickers.showPhone(turnOn = false) }
        // The Echo Show asks the set device to connect while it is away (a system install only).
        phoneAutoSwitch = activity.museSwitch(activity.getString(R.string.settings_row_phone_auto)) { on ->
            when {
                on && !app.phone.canReach() -> {
                    phoneAutoSwitch.isChecked = false
                    host.message(activity.getString(R.string.settings_phone_auto_unavailable))
                }
                on && app.phone.address == null -> {
                    phoneAutoSwitch.isChecked = false
                    pickers.showPhone(turnOn = false)
                }
                else -> app.phone.setAutoConnect(on)
            }
        }
        pane.row(activity.getString(R.string.settings_row_phone_auto)).addView(phoneAutoSwitch, 90, 60)
        // Talk only while the device the owner set is connected over Bluetooth.
        phoneRequiredSwitch = activity.museSwitch(activity.getString(R.string.settings_row_phone_required)) { on ->
            // Turning it on with no device set asks for one; cancelling leaves it off.
            if (on && app.phone.address == null) {
                phoneRequiredSwitch.isChecked = false
                pickers.showPhone(turnOn = true)
            } else {
                app.phone.setRequired(on)
            }
        }
        pane.row(activity.getString(R.string.settings_row_phone_required)).addView(phoneRequiredSwitch, 90, 60)
        // Only an Echo Show set up to take the phone's calls can record them.
        recordCallsSwitch = activity.museSwitch(activity.getString(R.string.settings_row_record_calls)) { on ->
            if (on) {
                recordCallsSwitch.isChecked = false
                host.askRecordCalls()
            } else app.phone.setRecordCalls(false)
        }
        if (app.phone.echo != null) pane.row(activity.getString(R.string.settings_row_record_calls)).addView(recordCallsSwitch, 90, 60)
        // Which of the iPhone's apps may show their notifications here.
        pane.row(activity.getString(R.string.settings_row_phone_notices)).option(activity.getString(R.string.settings_action_change)) { phoneNotices.show() }
        // Kept on this device; Muse gets it only with the owner's yes.
        sensorLogSwitch = activity.museSwitch(activity.getString(R.string.settings_row_sensor_log)) { Sensors.setLogging(it) }
        pane.row(activity.getString(R.string.settings_row_sensor_log)).addView(sensorLogSwitch, 90, 60)
        // What of the iPhone Muse may see: its notifications, calls and contacts.
        pane.row(activity.getString(R.string.settings_row_muse_access)).option(activity.getString(R.string.settings_action_change)) { museAccess.show() }
    }

    override fun render(st: MuseRoomsUiState) {
        phoneButton.text = activity.dropdown(when {
            st.phoneName.isEmpty() -> activity.getString(R.string.settings_phone_none)
            st.phoneConnected -> activity.getString(R.string.settings_phone_connected, st.phoneName)
            else -> activity.getString(R.string.settings_phone_away, st.phoneName)
        })
        phoneRequiredSwitch.isChecked = st.phoneRequired
        phoneAutoSwitch.isChecked = st.phoneAutoConnect
        phoneAutoSwitch.alpha = if (st.phoneCanReach) 1f else 0.45f
        recordCallsSwitch.isChecked = st.recordCalls
        sensorLogSwitch.isChecked = Sensors.logging.value
    }
}
