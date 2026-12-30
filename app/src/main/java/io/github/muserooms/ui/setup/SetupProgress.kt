package io.github.muserooms.ui.setup

import android.content.Context
import io.github.muserooms.link.PairingControls
import io.github.muserooms.service.MuseRoomsUiState
import io.github.muserooms.service.ScreenStage

/** Setup screens with a number: token, pairing, passcode. The done screen comes after them. */
internal const val SETUP_STEPS = 3
/**
 * The setup version each numbered screen came in (token, pairing, passcode). When an update
 * adds a screen, give it the next number and raise [SETUP_VERSION]: devices set up before
 * then see only the new screens, once, after the update.
 */
internal val SETUP_STEP_SINCE = intArrayOf(1, 1, 2)
internal const val SETUP_VERSION = 2

/** The number of the first screen that a device set up at version [done] has not seen, or null. */
internal fun firstNewStep(done: Int, since: IntArray = SETUP_STEP_SINCE): Int? =
    since.indexOfFirst { it > done }.takeIf { it >= 0 }?.plus(1)

/** Remembers which setup this device has been through, and offers what an update added since. */
internal class SetupProgress(context: Context, private val pairing: PairingControls) {
    private val prefs by lazy { context.getSharedPreferences("setup", Context.MODE_PRIVATE) }
    private var checked = false
    /** True while the setup shows only what an update added. */
    var forUpdate = false
        private set

    fun finish() {
        prefs.edit().putInt("done", SETUP_VERSION).apply()
        forUpdate = false
        pairing.openSetupStep(null)
    }

    /** Once per start, on standby: shows the setup screens an update added since this device was set up. */
    fun offerNew(st: MuseRoomsUiState) {
        if (checked || !st.hasSdkToken || !st.isPaired || st.effectiveStage != ScreenStage.STANDBY) return
        checked = true
        // A device set up before versions were kept is 1.
        val first = firstNewStep(prefs.getInt("done", 1)) ?: return
        forUpdate = true
        pairing.openSetupStep(first)
    }
}
