package io.github.muserooms.ui.settings

import android.app.Activity
import android.app.Dialog
import android.graphics.Typeface
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.inputmethod.EditorInfo
import android.widget.TextView
import io.github.muserooms.R
import io.github.muserooms.link.PairingControls
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.ui.common.MuseCard
import io.github.muserooms.ui.common.MuseCards

/** Asks for the SDK token and saves it; one that is refused can be entered again. */
internal class TokenDialog(private val activity: Activity, private val pairing: PairingControls, private val cards: MuseCards) {
    private var open: Dialog? = null

    /** The screen goes: a dialog cannot stay without it. */
    fun dismiss() {
        open?.dismiss()
        open = null
    }

    fun show() {
        val card = cards.card(720)
        card.text(activity.getString(R.string.dialog_token_title), 24, bold = true)
        val counter = card.text(activity.getString(R.string.dialog_token_counter_initial), 17, 0xFF94A3B8.toInt(), top = 12)
        val input = tokenInput(card, counter)
        fun save() {
            card.dialog.dismiss()
            val res = pairing.setToken(input.text.toString())
            if (res.isFailure) showError(res.exceptionOrNull())
        }
        input.setOnEditorActionListener { _, _, _ -> save(); true }
        card.buttons(card.button(activity.getString(R.string.dialog_cancel), false) { card.dialog.dismiss() },
            card.button(activity.getString(R.string.dialog_save), true) { save() })
        open = card.show(cancelable = true)
    }

    private fun tokenInput(card: MuseCard, counterText: TextView) = card.field(top = 10).apply {
        hint = "mgst_..."
        setText("mgst_")
        // Hidden like a password, and kept out of the keyboard's learning.
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        imeOptions = imeOptions or EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING
        typeface = Typeface.MONOSPACE
        // All of a token in one line.
        setTextSize(TypedValue.COMPLEX_UNIT_PX, card.s(19).toFloat())
        setSelection(text.length)
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val str = s?.toString()?.trim() ?: ""
                val ok = GadgetStateStore.isValidSdkToken(str)
                counterText.text = activity.getString(
                    if (ok) R.string.dialog_token_counter_valid else R.string.dialog_token_counter_progress,
                    str.length,
                )
                counterText.setTextColor(if (ok) 0xFF34D399.toInt() else 0xFF94A3B8.toInt())
            }
        })
    }

    private fun showError(failure: Throwable?) {
        val errMsg = when (val ex = failure) {
            is IllegalArgumentException, null -> activity.getString(R.string.dialog_token_error_fallback)
            else -> ex.message ?: activity.getString(R.string.dialog_token_error_fallback)
        }
        val card = cards.card(620)
        card.text(activity.getString(R.string.dialog_token_error_title), 24, bold = true)
        card.text(errMsg, 19, 0xD9FFFFFF.toInt(), top = 14)
        card.buttons(card.button(activity.getString(R.string.dialog_cancel), false) { card.dialog.dismiss() },
            card.button(activity.getString(R.string.dialog_retry_input), true) { card.dialog.dismiss(); show() })
        open = card.show(cancelable = true)
    }
}
