package io.github.muserooms.ui.settings

import android.app.Activity
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Switch
import android.widget.TextView
import io.github.muserooms.R
import io.github.muserooms.ask.OwnerPin
import io.github.muserooms.kiosk.Kiosk
import io.github.muserooms.muse.wakeword.WakeSensitivity
import io.github.muserooms.room.Sensors
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.service.ScreenControls
import io.github.muserooms.state.ChatTargets
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.talk.quick.QuickActions
import io.github.muserooms.ui.common.SegmentedChoice
import io.github.muserooms.ui.common.label
import io.github.muserooms.ui.common.place
import io.github.muserooms.ui.common.roundButton
import io.github.muserooms.wake.WakeWords
import kotlinx.coroutines.CoroutineScope

/** What the settings need of the screen they cover. */
internal interface SettingsHost {
    /** Somebody uses the screen. */
    fun touched()
    fun close()
    fun message(text: String)
    fun askRecordCalls()
}

/** The settings over the home screen: [build] makes them once, [render] shows the state. */
internal class SettingsScreen(
    private val activity: Activity, private val geo: ScreenGeometry, scope: CoroutineScope, private val host: SettingsHost, private val app: ScreenControls,
    cards: MuseCards, private val pickers: SettingsPickers, private val tokenDialog: TokenDialog,
    private val owner: OwnerGate, private val pin: OwnerPin, private val restTime: RestTime, badges: AppBadges,
) {
    private val pane = SettingsPane(activity, host::touched)
    private val quickActions = QuickActionsCard(activity, cards)
    private val phoneNotices = PhoneNoticesCard(activity, cards, scope, badges)
    private val museAccess = MuseAccessCard(activity, cards, app.phone)
    private val widgetHosts = WidgetHostsCard(activity, cards, scope)
    private val videoSites = VideoSitesCard(activity, cards)
    private val updates = UpdateRows(activity, scope, pickers, WhatsNewCard(activity, cards), app.updateApp, host::message)

    private lateinit var wordRow: LinearLayout
    private lateinit var word: TextView
    private lateinit var sensitivity: LinearLayout
    private lateinit var sensitivityChoice: SegmentedChoice
    private lateinit var modeChoice: SegmentedChoice
    private lateinit var silenceChoice: SegmentedChoice
    private lateinit var chatButton: TextView
    private lateinit var quickSwitch: Switch
    private lateinit var phoneButton: TextView
    private lateinit var phoneAutoSwitch: Switch
    private lateinit var phoneRequiredSwitch: Switch
    private lateinit var recordCallsSwitch: Switch
    private lateinit var sensorLogSwitch: Switch
    private lateinit var autoDimChoice: SegmentedChoice
    private lateinit var pairStatus: TextView
    private lateinit var tokenStatus: TextView
    private lateinit var pinStatus: TextView
    private lateinit var pinButton: TextView
    private lateinit var pinClearButton: TextView
    private lateinit var updateRow: View
    private var devicePage = 0

    fun build() = FrameLayout(activity).apply {
        setBackgroundColor(0xFF11172E.toInt())
        visibility = View.GONE
        isClickable = true
        place(activity.label(activity.getString(R.string.settings_title), 30, true).apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
        }, 40, 24, 400, 54)
        place(activity.roundButton(R.drawable.ic_close, activity.getString(R.string.cd_close)) { host.close() }, geo.designW - 94, 24, 54, 54)
        place(pane.rail, 24, 96, SETTINGS_RAIL_W, geo.designH - 96 - 16)
        place(pane.scroll, SETTINGS_PANE_X, 88, geo.designW - SETTINGS_PANE_X, geo.designH - 88)
        addTalk()
        addQuick()
        addPhone()
        addScreen()
        addMuse()
        addDevice()
        pane.select(0)
    }

    /** Turns to the first group, where the wake word is chosen. */
    fun showWakeWord() = pane.select(0)

    /** Turns to the update row. */
    fun showUpdate() {
        pane.select(devicePage)
        pane.scroll.post { pane.scroll.smoothScrollTo(0, updateRow.top - 120) }
    }

    private fun addTalk() {
        pane.section(activity.getString(R.string.settings_section_talk), R.drawable.ic_mic)
        // Only once a word was learned from the owner's voice.
        wordRow = pane.row(activity.getString(R.string.settings_row_wake_word))
        word = wordRow.picker { pickers.showWakeWord() }
        sensitivity = pane.row(activity.getString(R.string.settings_row_sensitivity, WakeWords.HEY_MUSE))
        renderWakeWord(WakeWords.state.value)
        sensitivityChoice = sensitivity.choice(listOf(R.string.settings_sensitivity_low, R.string.settings_sensitivity_default, R.string.settings_sensitivity_high).map(activity::getString)) {
            app.wake.setSensitivity(SENSITIVITIES[it])
        }
        val modes = pane.row(activity.getString(R.string.settings_row_call_mode))
        modeChoice = modes.choice(listOf(R.string.settings_mode_voice, R.string.settings_mode_video).map(activity::getString)) {
            if (app.state.value.videoCallEnabled != (it == 1)) app.talk.toggleVideo()
        }
        // How long a call waits through silence before it hangs up.
        val silence = pane.row(activity.getString(R.string.settings_row_silence))
        silenceChoice = silence.choice(listOf(R.string.settings_silence_short, R.string.settings_silence_standard, R.string.settings_silence_long).map(activity::getString)) {
            app.talk.setSilenceLength(it)
        }
        chatButton = pane.row(activity.getString(R.string.settings_row_chat)).picker { pickers.showChat() }
    }

    private fun addQuick() {
        pane.section(activity.getString(R.string.settings_section_quick), R.drawable.ic_bolt)
        quickSwitch = activity.museSwitch(activity.getString(R.string.settings_row_quick)) { QuickActions.setEnabled(it) }
        quickSwitch.isChecked = QuickActions.enabled.value
        // Two lines: the name, and in a few words what it does.
        pane.row(activity.getString(R.string.settings_row_quick)).apply {
            (getChildAt(0) as TextView).apply {
                text = android.text.SpannableStringBuilder(activity.getString(R.string.settings_row_quick)).apply {
                    append("\n")
                    val start = length
                    append(activity.getString(R.string.settings_row_quick_hint))
                    setSpan(android.text.style.AbsoluteSizeSpan(16), start, length, 0)
                    setSpan(android.text.style.ForegroundColorSpan(0x99FFFFFF.toInt()), start, length, 0)
                }
                setLineSpacing(4f, 1f)
            }
            layoutParams = (layoutParams as LinearLayout.LayoutParams).apply { height = 88 }
            (getChildAt(0).layoutParams as LinearLayout.LayoutParams).height = 88
            addView(quickSwitch, 90, 60)
        }
        pane.row(activity.getString(R.string.settings_row_quick_list)).option(activity.getString(R.string.settings_action_show)) { quickActions.show() }
    }

    private fun addPhone() {
        pane.section(activity.getString(R.string.settings_section_phone), R.drawable.ic_smartphone)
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

    private fun addScreen() {
        pane.section(activity.getString(R.string.settings_section_screen), R.drawable.ic_screen)
        pane.row(activity.getString(R.string.settings_row_widget_hosts)).option(activity.getString(R.string.settings_action_change)) { widgetHosts.show() }
        pane.row(activity.getString(R.string.settings_row_video_sites)).option(activity.getString(R.string.settings_action_change)) { videoSites.show() }
        // Off or a number of idle minutes before Muse goes to sleep.
        val sleep = pane.row(activity.getString(R.string.settings_row_auto_dim))
        autoDimChoice = sleep.choice(listOf(activity.getString(R.string.settings_auto_sleep_off)) + RestTime.CHOICES.map { activity.getString(R.string.settings_minutes, it) }) { index ->
            restTime.choose(index)
            host.touched()
            render(app.state.value)
        }
    }

    private fun addMuse() {
        pane.section(activity.getString(R.string.settings_section_muse), R.drawable.ic_bluetooth)
        val pairing = pane.row(activity.getString(R.string.settings_row_pairing))
        pairStatus = pairing.status()
        pairing.option(activity.getString(R.string.settings_action_repair)) {
            host.close()
            app.pairing.openSetupStep(2)
        }
        val token = pane.row(activity.getString(R.string.settings_row_token))
        tokenStatus = token.status()
        token.option(activity.getString(R.string.settings_action_change)) {
            host.close()
            tokenDialog.show()
        }
    }

    private fun addDevice() {
        devicePage = pane.section(activity.getString(R.string.settings_section_device), R.drawable.ic_gear)
        val pinRow = pane.row(activity.getString(R.string.settings_row_pin))
        pinStatus = pinRow.status()
        pinButton = pinRow.option(activity.getString(R.string.settings_action_change)) { owner.setNewPin() }
        pinClearButton = pinRow.option(activity.getString(R.string.settings_action_pin_clear)) {
            pin.clear()
            render(app.state.value)
        }
        updateRow = updates.addTo(pane)
        pane.row(activity.getString(R.string.settings_action_system_settings)).option(activity.getString(R.string.settings_action_open)) {
            host.close()
            Kiosk.openSystemSettings(activity)
        }
    }

    fun renderWakeWord(words: WakeWords.State) {
        // The owner's own word is private: the sample screens show the usual one.
        val phrase = if (app.state.value.previewTime != null) WakeWords.HEY_MUSE else words.phrase
        wordRow.visibility = if (words.own == null) View.GONE else View.VISIBLE
        word.text = activity.dropdown(activity.getString(R.string.settings_wake_quoted, phrase))
        (sensitivity.getChildAt(0) as TextView).text = activity.getString(R.string.settings_row_sensitivity, phrase)
    }

    fun render(st: MuseRoomsUiState) {
        renderWakeWord(WakeWords.state.value)
        val selectedChat = st.chats?.selected
        chatButton.text = when (selectedChat) {
            null -> activity.getString(R.string.settings_chat_load_error)
            ChatTargets.MAIN -> activity.dropdown(activity.getString(R.string.chat_main))
            else -> activity.dropdown(selectedChat)
        }
        chatButton.isEnabled = st.isPaired && st.chats != null
        phoneButton.text = activity.dropdown(when {
            st.phoneName.isEmpty() -> activity.getString(R.string.settings_phone_none)
            st.phoneConnected -> activity.getString(R.string.settings_phone_connected, st.phoneName)
            else -> activity.getString(R.string.settings_phone_away, st.phoneName)
        })
        phoneRequiredSwitch.isChecked = st.phoneRequired
        phoneAutoSwitch.isChecked = st.phoneAutoConnect
        recordCallsSwitch.isChecked = st.recordCalls
        sensorLogSwitch.isChecked = Sensors.logging.value
        quickSwitch.isChecked = QuickActions.enabled.value
        updates.render()
        phoneAutoSwitch.alpha = if (st.phoneCanReach) 1f else 0.45f
        sensitivityChoice.choose(SENSITIVITIES.indexOf(st.wakeSensitivity))
        modeChoice.choose(if (st.videoCallEnabled) 1 else 0)
        silenceChoice.choose(st.silenceLength)
        autoDimChoice.choose(restTime.index)
        val pinSet = pin.isSet
        pinStatus.text = activity.getString(if (pinSet) R.string.settings_pin_set else R.string.settings_pin_unset)
        pinStatus.setTextColor(if (pinSet) 0xFFB4C1DF.toInt() else 0xFFFFB4A8.toInt())
        pinButton.text = activity.getString(if (pinSet) R.string.settings_action_change else R.string.settings_action_pin_set)
        pinClearButton.visibility = if (pinSet) View.VISIBLE else View.GONE
        tokenStatus.text = if (st.hasSdkToken) activity.getString(R.string.settings_token_registered) else activity.getString(R.string.settings_token_unregistered)
        pairStatus.text = activity.getString(R.string.settings_pair_status, st.bleName,
            if (st.isPaired) st.linkStatusText else activity.getString(R.string.settings_pair_disconnected))
    }

    /** Shows what is known of a newer version, now. */
    fun renderUpdate() = updates.render()

    private companion object {
        const val SETTINGS_RAIL_W = 216
        const val SETTINGS_PANE_X = 264
        /** In the order of the settings row. */
        val SENSITIVITIES = listOf(WakeSensitivity.LOW, WakeSensitivity.DEFAULT, WakeSensitivity.HIGH)
    }
}
