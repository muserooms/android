package io.github.muserooms.ui.settings

import android.app.Activity
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.widget.Toast
import io.github.muserooms.R
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.service.ScreenControls
import io.github.muserooms.state.ChatAction
import io.github.muserooms.state.ChatTargets
import io.github.muserooms.ui.common.MuseCards
import io.github.muserooms.update.AppUpdater
import io.github.muserooms.wake.WakeWords
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The lists the settings' buttons open: the chat, the wake word, the phone and when updates install. */
internal class SettingsPickers(private val activity: Activity, private val scope: CoroutineScope, private val app: ScreenControls, private val cards: MuseCards) {
    private val choice = ChoiceCard(activity, cards)
    private var open: Dialog? = null
    val isShowing get() = open?.isShowing == true

    fun dismiss() {
        open?.dismiss()
    }

    private fun Dialog.keep() {
        open = this
        setOnDismissListener { if (open === it) open = null }
    }

    /** Chats deleted in Muse go off the list; the row in the settings follows by itself, the open list is made again. */
    fun dropGoneChats(list: Dialog? = null, listed: ChatTargets? = null) {
        scope.launch {
            app.talk.dropGoneChats()
            if (list == null || open !== list || app.state.value.chats == listed) return@launch
            list.dismiss()
            showChat()
        }
    }

    fun showChat() {
        val state = app.state.value
        val chats = state.chats ?: return
        val keys = listOf(ChatTargets.MAIN) + chats.threads.keys
        val mainLabel = activity.getString(R.string.chat_main)
        val labels = (listOf(mainLabel) + chats.threads.keys.map {
            if (it == mainLabel) "$it (${activity.getString(R.string.chat_side_label)})" else it
        })
        choice.show(activity.getString(R.string.dialog_chat_picker_title), labels, keys.indexOf(chats.selected),
            more = activity.getString(R.string.dialog_chat_new_button) to { showNewChat(state.pairedOwnerKey) }) { applyChat(state.pairedOwnerKey, keys[it]) }.keep()
        dropGoneChats(open, chats)
    }

    /** What wakes Muse: "Hey Muse", or the word learned from the owner's voice. */
    fun showWakeWord() {
        val words = WakeWords.state.value
        val labels = listOfNotNull(WakeWords.HEY_MUSE, words.own).map { activity.getString(R.string.settings_wake_quoted, it) }
        choice.show(activity.getString(R.string.settings_row_wake_word), labels, if (words.useOwn) 1 else 0) { app.wake.useOwn(it == 1) }.keep()
    }

    /** Off or daily: whether a newer version installs by itself at the set hour. */
    fun showAutoRepeat(onPicked: () -> Unit) {
        val labels = listOf(activity.getString(R.string.settings_auto_update_off), activity.getString(R.string.settings_auto_update_daily))
        choice.show(activity.getString(R.string.settings_row_auto_update), labels, if (AppUpdater.autoOn.value) 1 else 0) {
            AppUpdater.setAutoOn(it == 1)
            onPicked()
        }.keep()
    }

    /** The hour of the day a newer version installs by itself (not during a call). */
    fun showAutoUpdate(onPicked: () -> Unit) {
        val labels = (0..23).map { activity.getString(R.string.settings_auto_update_at, it) }
        choice.show(activity.getString(R.string.dialog_auto_update_title), labels, AppUpdater.autoHour.value.coerceAtLeast(0)) {
            AppUpdater.setAutoHour(it)
            onPicked()
        }.keep()
    }

    /** Picks the device the switch waits for; [turnOn] also turns the switch on once one is picked. */
    fun showPhone(turnOn: Boolean) {
        val phones = app.phone.bonded()
        val current = app.phone.address
        val checked = phones.indexOfFirst { it.address.equals(current, ignoreCase = true) }
        // Pair a phone first in the Bluetooth settings; it then shows in this list.
        choice.show(activity.getString(R.string.dialog_phone_title), phones.map { it.name }, checked, note = activity.getString(R.string.dialog_phone_empty),
            more = activity.getString(R.string.dialog_phone_bluetooth_settings) to { activity.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }) {
            app.phone.choose(phones[it])
            if (turnOn) app.phone.setRequired(true)
        }.keep()
    }

    private fun showNewChat(owner: String) {
        val card = cards.card(620)
        card.text(activity.getString(R.string.dialog_new_chat_title), 24, bold = true)
        card.text(activity.getString(R.string.dialog_new_chat_message, activity.getString(R.string.chat_first_message)), 19, 0xD9FFFFFF.toInt(), top = 12)
        val input = card.field().apply { hint = activity.getString(R.string.dialog_new_chat_hint) }
        fun make() { card.dialog.dismiss(); applyChat(owner, input.text.toString(), ChatAction.CREATE_AND_SELECT) }
        input.setOnEditorActionListener { _, _, _ -> make(); true }
        card.buttons(card.button(activity.getString(R.string.dialog_cancel), false) { card.dialog.dismiss() },
            card.button(activity.getString(R.string.dialog_new_chat_confirm), true) { make() })
        card.show(cancelable = true).keep()
    }

    private fun applyChat(owner: String, name: String, action: ChatAction = ChatAction.SELECT) {
        scope.launch {
            try {
                app.talk.changeChat(owner, name, action)
            } catch (e: CommandFailure) {
                Toast.makeText(activity, e.message, Toast.LENGTH_LONG).show()
            }
        }
    }
}

/** [text] on a button that opens a list. */
internal fun Context.dropdown(text: String): String = getString(R.string.dropdown_label, text)
