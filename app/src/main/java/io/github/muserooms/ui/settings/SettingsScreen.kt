package io.github.muserooms.ui.settings

import android.app.Activity
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import io.github.muserooms.R
import io.github.muserooms.ask.OwnerPin
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.service.ScreenControls
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.ui.common.MuseCards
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
    private val activity: Activity, private val geo: ScreenGeometry, scope: CoroutineScope, private val host: SettingsHost, app: ScreenControls,
    cards: MuseCards, pickers: SettingsPickers, tokenDialog: TokenDialog,
    owner: OwnerGate, pin: OwnerPin, restTime: RestTime, badges: AppBadges,
) {
    private val pane = SettingsPane(activity, host::touched)
    private val updates = UpdateRows(activity, scope, pickers, WhatsNewCard(activity, cards), app.updater, app.updateApp, host::message)
    private val talk = TalkSettings(activity, app, pickers)
    private val device = DeviceSettings(activity, owner, pin, updates, host)
    /** In the order of the tabs. */
    private val groups = listOf(
        talk,
        QuickActionSettings(activity, app.quickActions, QuickActionsCard(activity, cards, app.quickActions, app.widgets)),
        PhoneSettings(activity, app, pickers, host, PhoneNoticesCard(activity, cards, scope, badges, app.notices),
            MuseAccessCard(activity, cards, app.phone, app.notices, app.readGate)),
        ScreenSettings(activity, WidgetHostsCard(activity, cards, scope, app.widgets), restTime, host),
        MuseSettings(activity, app, tokenDialog, host),
        device,
    )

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
        for (group in groups) {
            pane.section(activity.getString(group.title), group.icon)
            group.addRows(pane)
        }
        turnTo(talk)
    }

    private fun turnTo(group: SettingsGroup) = pane.select(groups.indexOf(group))

    /** Turns to where the wake word is chosen. */
    fun showWakeWord() = turnTo(talk)

    /** Turns to the update row. */
    fun showUpdate() {
        turnTo(device)
        pane.scroll.post { pane.scroll.smoothScrollTo(0, device.updateRow.top - 120) }
    }

    fun render(st: MuseRoomsUiState) = groups.forEach { it.render(st) }

    fun renderWakeWord(words: WakeWords.State) = talk.renderWakeWord(words)

    /** Shows what is known of a newer version, now. */
    fun renderUpdate() = updates.render()

    private companion object {
        const val SETTINGS_RAIL_W = 216
        const val SETTINGS_PANE_X = 264
    }
}
