package io.github.muserooms.ui.settings

import android.app.Activity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import io.github.muserooms.R
import io.github.muserooms.muse.wakeword.WakeSensitivity
import io.github.muserooms.service.ScreenControls
import io.github.muserooms.state.ChatTargets
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.ui.common.SegmentedChoice
import io.github.muserooms.wake.WakeWords

/** How the owner talks with Muse: the wake word, voice or video, the silence and the chat. */
internal class TalkSettings(
    private val activity: Activity, private val app: ScreenControls, private val pickers: SettingsPickers,
) : SettingsGroup {
    override val title = R.string.settings_section_talk
    override val icon = R.drawable.ic_mic

    private lateinit var wordRow: LinearLayout
    private lateinit var word: TextView
    private lateinit var sensitivity: LinearLayout
    private lateinit var sensitivityChoice: SegmentedChoice
    private lateinit var modeChoice: SegmentedChoice
    private lateinit var silenceChoice: SegmentedChoice
    private lateinit var chatButton: TextView

    override fun addRows(pane: SettingsPane) {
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

    override fun render(st: MuseRoomsUiState) {
        renderWakeWord(WakeWords.state.value)
        val selectedChat = st.chats?.selected
        chatButton.text = when (selectedChat) {
            null -> activity.getString(R.string.settings_chat_load_error)
            ChatTargets.MAIN -> activity.dropdown(activity.getString(R.string.chat_main))
            else -> activity.dropdown(selectedChat)
        }
        chatButton.isEnabled = st.isPaired && st.chats != null
        sensitivityChoice.choose(SENSITIVITIES.indexOf(st.wakeSensitivity))
        modeChoice.choose(if (st.videoCallEnabled) 1 else 0)
        silenceChoice.choose(st.silenceLength)
    }

    fun renderWakeWord(words: WakeWords.State) {
        // The owner's own word is private: the sample screens show the usual one.
        val phrase = if (app.state.value.previewTime != null) WakeWords.HEY_MUSE else words.phrase
        wordRow.visibility = if (words.own == null) View.GONE else View.VISIBLE
        word.text = activity.dropdown(activity.getString(R.string.settings_wake_quoted, phrase))
        (sensitivity.getChildAt(0) as TextView).text = activity.getString(R.string.settings_row_sensitivity, phrase)
    }

    private companion object {
        /** In the order of the settings row. */
        val SENSITIVITIES = listOf(WakeSensitivity.LOW, WakeSensitivity.DEFAULT, WakeSensitivity.HIGH)
    }
}
