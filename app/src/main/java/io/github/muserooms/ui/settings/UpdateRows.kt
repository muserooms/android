package io.github.muserooms.ui.settings

import android.app.Activity
import android.graphics.Color
import android.view.View
import android.widget.TextView
import io.github.muserooms.BuildConfig
import io.github.muserooms.R
import io.github.muserooms.base.tried
import io.github.muserooms.update.AppUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The settings' rows about newer versions of the app. [onMessage] tells the owner how it went. */
internal class UpdateRows(
    private val activity: Activity, private val scope: CoroutineScope, private val pickers: SettingsPickers,
    private val whatsNew: WhatsNewCard, private val updater: AppUpdater, private val updateApp: () -> Unit, private val onMessage: (String) -> Unit,
) {
    private lateinit var updateStatus: TextView
    private lateinit var updateButton: TextView
    private lateinit var checkButton: TextView
    private lateinit var autoUpdateButton: TextView
    private lateinit var autoRepeatButton: TextView

    /** Adds the rows to [pane]; returns the first. */
    fun addTo(pane: SettingsPane): View {
        // The version it is on or a newer one, then Check and Update.
        val update = pane.row(activity.getString(R.string.settings_row_update))
        updateStatus = update.status()
        checkButton = update.option(activity.getString(R.string.settings_action_check)) { onCheckButton() }
        updateButton = update.option(activity.getString(R.string.settings_action_update)) { onUpdateButton() }
        pane.row(activity.getString(R.string.settings_row_whats_new)).option(activity.getString(R.string.settings_action_show)) { whatsNew.show() }
        // Off or daily, and apart from it the hour a newer version installs by itself.
        val auto = pane.row(activity.getString(R.string.settings_row_auto_update))
        autoRepeatButton = auto.option("") { pickers.showAutoRepeat { render() } }
        autoUpdateButton = auto.option("") { pickers.showAutoUpdate { render() } }
        return update
    }

    private val renderUpdateAgain = Runnable { render() }

    fun render() {
        val found = updater.available.value
        updateStatus.text = when {
            updater.working.value -> activity.getString(R.string.settings_update_checking)
            found != null -> activity.getString(R.string.settings_update_available, activity.versionAndDay(found.version, found.date))
            else -> activity.getString(R.string.settings_update_latest,
                activity.versionAndDay(BuildConfig.VERSION_NAME, BuildConfig.BUILD_DATE))
        }
        updateStatus.setTextColor(if (found != null) Color.WHITE else 0xFFB4C1DF.toInt())
        // Check whenever nothing runs; Update only with a newer version and where it can install
        // (a release build as the device owner).
        val idle = !updater.working.value
        // Once a minute at most: the button comes back by itself.
        val wait = updater.checkAgainInMs()
        checkButton.removeCallbacks(renderUpdateAgain)
        if (wait > 0) checkButton.postDelayed(renderUpdateAgain, wait)
        val mayCheck = idle && wait == 0L
        checkButton.isEnabled = mayCheck
        checkButton.alpha = if (mayCheck) 1f else 0.45f
        val usable = idle && found != null && updater.canUpdate()
        updateButton.isEnabled = usable
        updateButton.alpha = if (usable) 1f else 0.45f
        val on = updater.autoOn.value
        autoRepeatButton.text = activity.dropdown(activity.getString(if (on) R.string.settings_auto_update_daily else R.string.settings_auto_update_off))
        autoUpdateButton.text = activity.dropdown(activity.getString(R.string.settings_auto_update_at, updater.autoHour.value))
        // A build that cannot install by itself (built here, or not the device owner) offers neither;
        // the hour matters only while it is on.
        val can = updater.canUpdate()
        autoRepeatButton.isEnabled = can
        autoRepeatButton.alpha = if (can) 1f else 0.45f
        autoUpdateButton.isEnabled = can && on
        autoUpdateButton.alpha = if (can && on) 1f else 0.45f
    }

    private fun onUpdateButton() {
        val found = updater.available.value ?: return
        if (!updater.canUpdate()) { onMessage(activity.getString(R.string.settings_update_cannot)); return }
        onMessage(activity.getString(R.string.settings_update_started, found.version))
        updateApp()
    }

    private fun onCheckButton() {
        scope.launch {
            val r = tried { withContext(Dispatchers.IO) { updater.check() } }
            onMessage(when {
                r.isFailure -> activity.getString(R.string.settings_update_failed)
                r.getOrNull() == null -> activity.getString(R.string.settings_update_none)
                else -> r.getOrNull()!!.let { activity.getString(R.string.settings_update_available, activity.versionAndDay(it.version, it.date)) }
            })
        }
    }
}
