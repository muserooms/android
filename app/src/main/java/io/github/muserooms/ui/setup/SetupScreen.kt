package io.github.muserooms.ui.setup

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import io.github.muserooms.R
import io.github.muserooms.link.PairingControls
import io.github.muserooms.screen.ScreenGeometry
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.ui.common.MUSE_BLUE
import io.github.muserooms.ui.common.label
import io.github.muserooms.ui.common.place
import io.github.muserooms.ui.common.roundButton
import io.github.muserooms.ui.common.roundedBg
import io.github.muserooms.ui.room.StillPicture
import kotlinx.coroutines.flow.StateFlow

/** What the setup needs of the screen it covers. */
internal interface SetupHost {
    val pinIsSet: Boolean
    /** Somebody uses the screen. */
    fun touched()
    fun enterToken()
    fun setNewPin(onSet: () -> Unit)
}

private const val DONE_COLUMN = 220

/**
 * Setup in four screens: the SDK token, pairing with the Muse app, the passcode, and done. The
 * same ground and buttons as the settings; a bar at the top shows how far along it is.
 * [render] shows the step the state is at.
 */
internal class SetupScreen(
    private val context: Context,
    private val geo: ScreenGeometry,
    museMark: Bitmap,
    private val still: StillPicture,
    private val host: SetupHost,
    private val state: StateFlow<MuseRoomsUiState>,
    private val pairing: PairingControls,
) {
    private val progress = SetupProgress(context, pairing)

    private val bar = LinearLayout(context).apply { gravity = Gravity.CENTER }
    private val closeButton = context.roundButton(R.drawable.ic_close, context.getString(R.string.cd_back_to_standby)) {
        // Closing what an update added counts as seen: it is not offered again.
        if (progress.forUpdate) progress.finish() else pairing.openSetupStep(null)
    }
    private val header = text(17, 0xFF8FA3CC.toInt(), bold = true)
    private val title = text(32, Color.WHITE, bold = true)
    private val status = text(20, 0xFFD4DAEF.toInt())
    private val helpTitle = text(17, 0xFF8FA3CC.toInt(), bold = true)
    private val help = text(18, 0xFFD4DAEF.toInt())
    private val secondaryButton = context.label("", 20, true).apply {
        background = roundedBg(0x12FFFFFF, 28f, 0x2BFFFFFF, 1)
        setPadding(28, 0, 28, 0)
    }
    private val primaryButton = context.label("", 20, true).apply { setPadding(32, 0, 32, 0) }

    // The owner's Muse in a round frame on the done screen.
    private val avatarImage = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) = outline.setOval(0, 0, view.width, view.height)
        }
        clipToOutline = true
    }
    private val avatar = FrameLayout(context).apply {
        visibility = View.GONE
        background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(0x12FFFFFF)
            setStroke(4, MUSE_BLUE)
        }
        setPadding(8, 8, 8, 8)
        addView(avatarImage, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
    }

    val view = FrameLayout(context).apply {
        visibility = View.GONE
        setBackgroundColor(0xFF11172E.toInt())
        isClickable = true
        place(ImageView(context).apply {
            setImageBitmap(museMark)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }, geo.mark.x, geo.mark.y, geo.mark.w, geo.mark.h)
        repeat(SETUP_STEPS) { i ->
            bar.addView(View(context), LinearLayout.LayoutParams(72, 6).apply { if (i > 0) marginStart = 10 })
        }
        place(bar, (geo.designW - 300) / 2, 44, 300, 6)
        place(closeButton, geo.designW - 94, 24, 54, 54)
        val textW = geo.designW - 96
        place(header, 48, 92, textW, 26)
        place(title, 48, 120, textW, 46)
        place(status, 48, 174, textW, 64)
        place(helpTitle, 48, 258, textW, 26)
        place(help, 48, 286, textW, 100)
        val actions = LinearLayout(context).apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL }
        actions.addView(secondaryButton, LinearLayout.LayoutParams(WRAP_CONTENT, 56).apply { marginEnd = 14 })
        actions.addView(primaryButton, WRAP_CONTENT, 56)
        place(actions, 48, geo.designH - 92, textW, 56)
        // Centred over the done button, which takes the column's width on that screen.
        place(avatar, geo.designW - 48 - DONE_COLUMN / 2 - 92, 124, 184, 184)
    }

    /** Shows, once per start, the screens an update added. */
    fun offerNew(st: MuseRoomsUiState) = progress.offerNew(st)

    fun render(st: MuseRoomsUiState) {
        val step = st.effectiveSetupStep
        closeButton.visibility = if (st.hasSdkToken && st.isPaired) View.VISIBLE else View.GONE
        if (step > SETUP_STEPS) still.follow(st.avatarAssets)
        renderAvatar(still.bitmap?.takeIf { step > SETUP_STEPS })
        for (i in 0 until bar.childCount) {
            bar.getChildAt(i).background = roundedBg(if (i < step) MUSE_BLUE else 0x2BFFFFFF, 3f)
        }
        header.text = when {
            step > SETUP_STEPS -> context.getString(R.string.setup_done_header)
            progress.forUpdate -> context.getString(R.string.setup_new_header)
            else -> context.getString(R.string.setup_step_of, step, SETUP_STEPS)
        }
        when (step) {
            1 -> renderToken(st)
            2 -> renderPairing(st)
            3 -> renderPin()
            else -> renderDone(st)
        }
    }

    private fun renderAvatar(picture: Bitmap?) {
        if (avatarImage.drawable == null || (avatarImage.drawable as? BitmapDrawable)?.bitmap !== picture) {
            avatarImage.setImageBitmap(picture)
        }
        avatar.visibility = if (picture != null) View.VISIBLE else View.GONE
        primaryButton.minWidth = if (picture != null) DONE_COLUMN else 0
    }

    private fun renderToken(st: MuseRoomsUiState) {
        title.text = context.getString(R.string.setup_token_title)
        if (st.hasSdkToken) {
            status.text = context.getString(R.string.setup_token_done, st.sdkTokenMasked)
            primary(R.string.setup_next) { pairing.openSetupStep(2) }
            secondary(R.string.setup_token_again) { host.enterToken() }
        } else {
            status.text = context.getString(R.string.setup_token_lead)
            primary(R.string.setup_token_enter) { host.enterToken() }
            noSecondary()
        }
        helpTitle.text = context.getString(R.string.setup_token_help_title)
        help.text = context.getString(R.string.setup_token_help)
    }

    private fun renderPairing(st: MuseRoomsUiState) {
        title.text = context.getString(R.string.setup_pair_title)
        if (st.pairingWindowOpen) {
            status.text = context.getString(R.string.setup_pair_open, st.pairingRemainingSec / 60, st.pairingRemainingSec % 60) +
                st.pairingStatusText.takeIf { it.isNotBlank() }?.let { "\n$it" }.orEmpty()
            primary(R.string.setup_pair_stop, filled = false) { pairing.stop() }
        } else {
            status.text = st.pairingStatusText.ifEmpty {
                context.getText(if (st.needsPairingRepair) R.string.setup_pair_repair else R.string.setup_pair_lead)
            }
            primary(R.string.setup_pair_start) { pairing.start(force = st.isPaired) }
        }
        secondary(R.string.setup_back) {
            pairing.stop()
            pairing.openSetupStep(1)
        }
        helpTitle.text = context.getString(R.string.setup_pair_help_title)
        help.text = context.getString(R.string.setup_pair_help, st.bleName)
    }

    private fun renderPin() {
        title.text = context.getString(R.string.setup_pin_title)
        if (host.pinIsSet) {
            status.text = context.getString(R.string.setup_pin_done)
            primary(R.string.setup_next) { pairing.openSetupStep(4) }
            secondary(R.string.setup_pin_again) { host.setNewPin { render(state.value) } }
        } else {
            status.text = context.getString(R.string.setup_pin_lead)
            primary(R.string.setup_pin_set) { host.setNewPin { pairing.openSetupStep(4) } }
            secondary(R.string.setup_later) { pairing.openSetupStep(4) }
        }
        helpTitle.text = context.getString(R.string.setup_pin_help_title)
        help.text = context.getString(R.string.setup_pin_help)
    }

    private fun renderDone(st: MuseRoomsUiState) {
        title.text = if (progress.forUpdate) context.getString(R.string.setup_done_update_title)
            else context.getString(R.string.setup_done_title, st.museName)
        status.text = context.getString(R.string.setup_done_lead)
        primary(R.string.setup_done_start) { progress.finish() }
        noSecondary()
        helpTitle.text = context.getString(R.string.setup_done_help_title)
        help.text = context.getText(R.string.setup_done_help)
    }

    private fun primary(text: Int, filled: Boolean = true, action: () -> Unit) = primaryButton.apply {
        this.text = context.getString(text)
        background = if (filled) roundedBg(MUSE_BLUE, 28f) else roundedBg(0x12FFFFFF, 28f, 0x2BFFFFFF, 1)
        setTextColor(Color.WHITE)
        setOnClickListener { host.touched(); action() }
    }

    private fun secondary(text: Int, action: () -> Unit) = secondaryButton.apply {
        visibility = View.VISIBLE
        this.text = context.getString(text)
        setOnClickListener { host.touched(); action() }
    }

    private fun noSecondary() { secondaryButton.visibility = View.GONE }

    private fun text(size: Int, color: Int, bold: Boolean = false) = context.label("", size, bold).apply {
        gravity = Gravity.START or Gravity.TOP
        setTextColor(color)
        setLineSpacing(6f, 1f)
    }
}
