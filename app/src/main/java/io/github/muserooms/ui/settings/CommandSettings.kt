package io.github.muserooms.ui.settings

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.SystemClock
import android.provider.Settings
import io.github.muserooms.ask.CommandPermissions
import io.github.muserooms.service.MediaAccessService
import io.github.muserooms.service.MuseRoomsRuntime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A command of Muse's that needs a permission of Android's: its settings page opens, and the command runs once the owner is
 * back from there. [message] tells how it went.
 */
internal class CommandSettings(private val activity: Activity, private val scope: CoroutineScope, private val message: (String) -> Unit) {
    fun resumed() {
        val permissions = MuseRoomsRuntime.commandPermissions
        permissions.openSettings = ::open
        val command = permissions.takeOnReturn() ?: return
        scope.launch {
            message(withContext(Dispatchers.IO) {
                command.retry(SystemClock.elapsedRealtime(), activity) { name, params, owner ->
                    MuseRoomsRuntime.executeDeviceCommand(name, params, owner)
                }
            })
        }
    }

    fun paused() { MuseRoomsRuntime.commandPermissions.openSettings = null }

    private fun open(command: CommandPermissions.Pending): Boolean {
        val intent = if (command.brightness) {
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:${activity.packageName}"))
        } else {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
                Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                ComponentName(activity, MediaAccessService::class.java).flattenToString(),
            )
        }
        return try {
            activity.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
