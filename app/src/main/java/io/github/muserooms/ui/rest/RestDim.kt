package io.github.muserooms.ui.rest

import android.content.Context
import android.view.View
import android.view.Window
import android.view.WindowManager
import io.github.muserooms.device.DeviceProfile
import io.github.muserooms.ui.common.Fades

/** The dark of a resting screen: the panel's brightness, a [scrim] over everything and a [shade] over the room. */
internal class RestDim(context: Context, private val window: Window, private val fades: Fades) {
    val scrim = View(context).apply {
        setBackgroundColor(0x33000000)
        visibility = View.GONE
        isClickable = false
    }
    /** Over the room while resting: dims it right down, or a little over a sleeping clip. */
    val shade = View(context).apply { visibility = View.GONE }
    private var low: Boolean? = null

    fun setLow(on: Boolean) {
        scrim.visibility = if (on) View.VISIBLE else View.GONE
        if (low == on) return
        low = on
        val lp = window.attributes
        lp.screenBrightness = if (on) DeviceProfile.current.screen.restPercent / 100f else WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = lp
    }

    /** Resting without a sleeping clip: the room stays, dimmed right down. */
    fun setShade(resting: Boolean, sleepClip: Boolean) {
        fades.fade(shade, resting, ms = 600L)
        shade.setBackgroundColor(if (sleepClip) 0x59000000 else 0xB3000000.toInt())
    }
}
