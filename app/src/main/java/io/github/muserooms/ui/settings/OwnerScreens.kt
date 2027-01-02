package io.github.muserooms.ui.settings

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import io.github.muserooms.ask.OwnerPin
import io.github.muserooms.phone.CallOut
import io.github.muserooms.phone.recording.RecordAsk
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.service.ScreenControls
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.ui.common.MuseCards
import io.github.muserooms.ui.standby.NOTICE_ICON
import io.github.muserooms.ui.standby.appBadge
import io.github.muserooms.ui.standby.showNoticeIcon
import io.github.muserooms.wake.WakeAsk
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/** What the owner's screens need of the one they cover. */
internal interface OwnerHost {
    /** Somebody uses the screen. */
    fun touched()
    /** A question comes up: the screen wakes from rest. */
    fun wake()
    /** Closes the web page, which would lie over the question. */
    fun closePage()
    fun message(text: String)
    /** What shows may have changed. */
    fun changed()
}

/**
 * What the owner sets and is asked, over the other screens: the settings ([overlay]), the passcode pad on [root], and the
 * cards with a question. [follow] shows the questions as they come.
 */
internal class OwnerScreens(
    activity: Activity, private val root: FrameLayout, geo: ScreenGeometry, private val scope: CoroutineScope,
    private val app: ScreenControls, mark: () -> Bitmap, private val host: OwnerHost,
) {
    private val pin = OwnerPin.of(activity)
    val restTime = RestTime(activity.getSharedPreferences("display", Context.MODE_PRIVATE))
    val cards = MuseCards(activity, geo.scale, host::touched)
    private val pinPad: PinPad = PinPad(activity, root, geo, scope, mark, host::touched) { questions.askWidgetHosts() }
    val gate: OwnerGate = OwnerGate(activity, pin, pinPad, { app.state.value }) { if (settingsOpen) settings.render(app.state.value) }
    private val pickers = SettingsPickers(activity, scope, app, cards)
    val questions = OwnerQuestions(activity, cards, gate, pinPad, scope, app.state, app.widgets, app.phone.callOut, app.ownerAsk, { pickers.isShowing }, host::wake)
    private val consents = ConsentCards(activity, cards, gate, app.phone, host::wake)
    private val voiceCard = VoiceCard(activity, cards, scope, app.wake.enrollment)
    private val tokenDialog = TokenDialog(activity, app.pairing, cards)

    private val settingsHost = object : SettingsHost {
        override fun touched() = host.touched()
        // With a look at the rest of the screen, so the room (paused under the settings) plays again.
        override fun close() = showSettings(false)
        override fun message(text: String) = host.message(text)
        override fun askRecordCalls() = consents.askRecordCalls()
    }
    private val badges = object : AppBadges {
        override fun badge(app: String, name: String, icon: Bitmap?, letterSize: Int, radius: Float) = activity.appBadge(app, name, icon, letterSize, radius)
        override fun fill(badge: FrameLayout, icon: Bitmap) {
            badge.findViewWithTag<ImageView>(NOTICE_ICON)?.let { if (it.drawable == null) showNoticeIcon(it, icon) }
        }
    }
    private val settings: SettingsScreen =
        SettingsScreen(activity, geo, scope, settingsHost, app, cards, pickers, tokenDialog, gate, pin, restTime, badges)

    /** The settings, for the screen to lay over the others. */
    val overlay: FrameLayout = settings.build()

    val settingsOpen get() = overlay.visibility == View.VISIBLE
    val pinOpen get() = pinPad.isOpen
    val pinIsSet get() = pin.isSet
    /** Something here lies over the room. */
    val cover get() = settingsOpen || pinOpen || cards.anyShowing

    /** Shows each question while it waits, and what the settings tell as it changes. */
    fun follow() {
        scope.launch { app.readGate.question.collect { questions.askMuseReads(it) } }
        scope.launch { app.phone.callOut.card.collect { askCallOut(it) } }
        scope.launch { app.wake.word.collect { settings.renderWakeWord(it); host.changed() } }
        scope.launch { app.wake.enrollment.session.collect { voiceCard.follow(it) } }
        scope.launch { WakeAsk.question.collect { q -> pinPad.drop(q); consents.askWakeWord(q) } }
        scope.launch { RecordAsk.question.collect { q -> pinPad.drop(q); if (q != null) consents.askRecordCalls() else consents.dismissRecordCalls() } }
        // A newer version found: the standby pill says so, and the settings row follows.
        scope.launch {
            combine(app.updater.available, app.updater.working, app.updater.autoHour, app.updater.autoOn) { _, _, _, _ -> }
                .collect { settings.renderUpdate(); host.changed() }
        }
    }

    /** Opens the settings for the owner. */
    fun openSettings() = open {}
    /** Opens them at the update row, or where the wake word is chosen; behind the passcode, as always. */
    fun openUpdate() = open { settings.showUpdate() }
    fun openWakeWord() = open { settings.showWakeWord() }

    private fun open(then: () -> Unit) {
        gate.withOwner {
            gate.unlocked = true
            settings.render(app.state.value)
            showSettings(true)
            then()
        }
    }

    private fun showSettings(shown: Boolean) {
        overlay.visibility = if (shown) View.VISIBLE else View.GONE
        if (shown) pickers.dropGoneChats() else gate.unlocked = false
        host.changed()
    }

    /** The settings go because of what else shows; whoever asks draws the screen anew itself. */
    fun hideSettings() { overlay.visibility = View.GONE }

    fun enterToken() = tokenDialog.show()
    fun setNewPin(onSet: () -> Unit) = gate.setNewPin(onSet)

    /** The Back key: what lies on top goes. */
    fun closePin() = pinPad.cancel()
    fun closeSettings() = showSettings(false)

    /** The settings, the passcode pad and open questions; a question left like this counts as not answered. */
    fun closeAll() {
        pinPad.close()
        if (settingsOpen) showSettings(false)
        pickers.dismiss()
        cards.dismissAll()
    }

    /** The owner sends the screen to rest: a card would shine on over it, and take the touch that wakes it. */
    fun restBegins() = cards.dismissAll()

    /** The home screen has gone: so have the lists of the settings. */
    fun dismissPickers() = pickers.dismiss()

    /** A conversation begins: the pad would lie over it, and its PIN would open the settings over it. Not inside the render that tells. */
    fun conversationBegins() {
        if (pinPad.isOpen) pinPad.view().let { v -> root.post { pinPad.close(v) } }
    }

    fun render(st: MuseRoomsUiState) { if (settingsOpen) settings.render(st) else gate.unlocked = false }

    /** Muse is asked to call someone: the call card asks the owner, who answers there or by voice. */
    private fun askCallOut(card: CallOut.Card?) {
        pinPad.drop(card)
        app.ownerAsk.callTarget = null
        if (card != null && !card.placing) {
            host.wake()
            host.closePage()
            uncoverCard()
            // A yes said aloud needs an owner no PIN is needed for.
            app.ownerAsk.callTarget = { yes -> if (!yes || gate.trusted()) card.answer(yes) }
        }
        host.changed()
        if (card == null) questions.askWidgetHosts()
    }

    /** What the owner had open would lie over the call card. A widget's question comes again once the card has gone. */
    private fun uncoverCard() {
        pinPad.close()
        if (settingsOpen) showSettings(false)
        pickers.dismiss()
        questions.dismissHosts()
    }

    fun release() {
        questions.dismissHosts()
        pickers.dismiss()
        tokenDialog.dismiss()
    }
}
