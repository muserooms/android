package io.github.muserooms.admin

import android.content.BroadcastReceiver
import android.content.Intent
import io.github.muserooms.service.AdminCommandReceiver
import io.github.muserooms.service.MuseRoomsRuntime
import io.github.muserooms.update.AppUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

/** Looking for a newer version of the app, and installing it, from ADB. */
internal val UPDATE_ADMIN: Map<String, AdminCommand> = mapOf(
    "io.github.muserooms.ACTION_CHECK_UPDATE" to AdminCommand { _, intent -> checkUpdate(intent) },
)

private fun BroadcastReceiver.checkUpdate(intent: Intent) {
    // Checks GitHub Releases now; --ez install true also installs a valid newer version.
    val install = intent.getBooleanExtra("install", false)
    val pending = goAsync()
    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
        try {
            // It can take minutes, and an install waits for a conversation to end: it goes on without this command.
            val work = CoroutineScope(Dispatchers.IO).async {
                if (install) MuseRoomsRuntime.updateApp() else AppUpdater.check()?.let { "found ${it.version}" } ?: "up to date"
            }
            work.invokeOnCompletion { e -> if (e != null) android.util.Log.w("AppUpdater", "update command failed: ${e.message}") }
            pending.resultData = "OK: " + AdminCommandReceiver.answerSoon(work)
            pending.resultCode = 0
        } catch (e: Exception) {
            pending.resultCode = 1
            pending.resultData = "ERROR: ${e.message}"
        } finally { pending.finish() }
    }
}
