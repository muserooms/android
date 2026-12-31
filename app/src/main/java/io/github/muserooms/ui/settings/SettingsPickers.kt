package io.github.muserooms.ui.settings

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.provider.Settings
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.Toast
import io.github.muserooms.R
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.service.ScreenControls
import io.github.muserooms.state.ChatAction
import io.github.muserooms.state.ChatTargets
import io.github.muserooms.ui.common.mint
import io.github.muserooms.update.AppUpdater
import io.github.muserooms.wake.WakeWords
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The lists the settings' buttons open: the chat, the wake word, the phone and when updates install. */
internal class SettingsPickers(private val activity: Activity, private val scope: CoroutineScope, private val app: ScreenControls) {
    private var open: AlertDialog? = null
    val isShowing get() = open?.isShowing == true

    fun dismiss() {
        open?.dismiss()
    }

    private fun AlertDialog.Builder.showPicker() {
        open = show().apply {
            getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(mint)
            getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(Color.WHITE)
            getButton(AlertDialog.BUTTON_NEUTRAL).setTextColor(mint)
            setOnDismissListener { if (open === it) open = null }
        }
    }

    /** Chats deleted in Muse go off the list; the row in the settings follows by itself, the open list is made again. */
    fun dropGoneChats(list: AlertDialog? = null, listed: ChatTargets? = null) {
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
        }).toTypedArray()
        AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(activity.getString(R.string.dialog_chat_picker_title))
            .setSingleChoiceItems(labels, keys.indexOf(chats.selected)) { dialog, index ->
                dialog.dismiss()
                applyChat(state.pairedOwnerKey, keys[index])
            }
            .setNeutralButton(activity.getString(R.string.dialog_chat_new_button)) { _, _ -> showNewChat(state.pairedOwnerKey) }
            .setNegativeButton(activity.getString(R.string.dialog_cancel), null)
            .showPicker()
        dropGoneChats(open, chats)
    }

    /** What wakes Muse: "Hey Muse", or the word learned from the owner's voice. */
    fun showWakeWord() {
        val words = WakeWords.state.value
        val labels = listOfNotNull(WakeWords.HEY_MUSE, words.own).map { activity.getString(R.string.settings_wake_quoted, it) }.toTypedArray()
        AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(activity.getString(R.string.settings_row_wake_word))
            .setSingleChoiceItems(labels, if (words.useOwn) 1 else 0) { dialog, index ->
                dialog.dismiss()
                app.wake.useOwn(index == 1)
            }
            .setNegativeButton(activity.getString(R.string.dialog_cancel), null)
            .showPicker()
    }

    /** Off or daily: whether a newer version installs by itself at the set hour. */
    fun showAutoRepeat(onPicked: () -> Unit) {
        val labels = arrayOf(activity.getString(R.string.settings_auto_update_off), activity.getString(R.string.settings_auto_update_daily))
        AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(activity.getString(R.string.settings_row_auto_update))
            .setSingleChoiceItems(labels, if (AppUpdater.autoOn.value) 1 else 0) { dialog, index ->
                dialog.dismiss()
                AppUpdater.setAutoOn(index == 1)
                onPicked()
            }
            .setNegativeButton(activity.getString(R.string.dialog_cancel), null)
            .showPicker()
    }

    /** The hour of the day a newer version installs by itself (not during a call). */
    fun showAutoUpdate(onPicked: () -> Unit) {
        val u = AppUpdater
        val hours = (0..23).toList()
        val labels = hours.map { activity.getString(R.string.settings_auto_update_at, it) }.toTypedArray()
        AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(activity.getString(R.string.dialog_auto_update_title))
            .setSingleChoiceItems(labels, hours.indexOf(u.autoHour.value).coerceAtLeast(0)) { dialog, index ->
                dialog.dismiss()
                u.setAutoHour(hours[index])
                onPicked()
            }
            .setNegativeButton(activity.getString(R.string.dialog_cancel), null)
            .showPicker()
    }

    /** Picks the device the switch waits for; [turnOn] also turns the switch on once one is picked. */
    fun showPhone(turnOn: Boolean) {
        val phones = app.phone.bonded()
        val current = app.phone.address
        val labels = phones.map { it.name }.toTypedArray()
        val checked = phones.indexOfFirst { it.address.equals(current, ignoreCase = true) }
        AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(activity.getString(R.string.dialog_phone_title))
            .apply { if (phones.isEmpty()) setMessage(activity.getString(R.string.dialog_phone_empty)) }
            .setSingleChoiceItems(labels, checked) { dialog, index ->
                dialog.dismiss()
                app.phone.choose(phones[index])
                if (turnOn) app.phone.setRequired(true)
            }
            // Pair a phone first in the Bluetooth settings; it then shows in this list.
            .setNeutralButton(activity.getString(R.string.dialog_phone_bluetooth_settings)) { _, _ ->
                activity.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
            }
            .setNegativeButton(activity.getString(R.string.dialog_cancel), null)
            .showPicker()
    }

    private fun showNewChat(owner: String) {
        val input = EditText(activity).apply {
            hint = activity.getString(R.string.dialog_new_chat_hint)
            setSingleLine()
        }
        AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle(activity.getString(R.string.dialog_new_chat_title))
            .setMessage(activity.getString(R.string.dialog_new_chat_message, activity.getString(R.string.chat_first_message)))
            .setView(FrameLayout(activity).apply {
                setPadding(24, 8, 24, 0)
                addView(input, MATCH_PARENT, WRAP_CONTENT)
            })
            .setPositiveButton(activity.getString(R.string.dialog_new_chat_confirm)) { _, _ -> applyChat(owner, input.text.toString(), ChatAction.CREATE_AND_SELECT) }
            .setNegativeButton(activity.getString(R.string.dialog_cancel), null)
            .showPicker()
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
