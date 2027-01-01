package io.github.muserooms.admin

import android.content.BroadcastReceiver
import android.content.Intent
import io.github.muserooms.browser.BrowserActions
import io.github.muserooms.browser.BrowserControls
import io.github.muserooms.browser.SpaceControls
import io.github.muserooms.browser.WebAddress
import io.github.muserooms.notice.scheduled.NoticeControls
import io.github.muserooms.room.RoomControls
import io.github.muserooms.service.MuseRoomsRuntime
import io.github.muserooms.widget.WidgetControls
import kotlinx.coroutines.launch
import org.json.JSONObject

/** What Muse does with the room, widgets, notices and web pages, from ADB without Muse. */
internal val MUSE_ADMIN: Map<String, AdminCommand> = mapOf(
    "io.github.muserooms.ACTION_SCENE_ACTION" to AdminCommand { _, intent -> sceneAction(intent) },
    "io.github.muserooms.ACTION_SHOW_WIDGET" to AdminCommand { _, intent -> showWidget(intent) },
    "io.github.muserooms.ACTION_SEND_NOTICE" to AdminCommand { _, intent -> sendNotice(intent) },
    "io.github.muserooms.ACTION_BROWSER" to AdminCommand(debugOnly = true) { _, intent -> browser(intent) },
    "io.github.muserooms.ACTION_OPEN_MUSE" to AdminCommand { _, intent -> openMuse(intent) },
)

private fun BroadcastReceiver.sceneAction(intent: Intent) {
    val name = intent.getStringExtra("name") ?: ""
    resultData = RoomControls.playLocally(name)
    resultCode = if (resultData.startsWith("OK")) 0 else 1
}

private fun BroadcastReceiver.showWidget(intent: Intent) {
    // adb check without Muse: --es name <widget> [--ei minutes N]; 0 minutes hides it.
    resultData = WidgetControls.showLocally(intent.getStringExtra("name") ?: "", intent.getIntExtra("minutes", 10), MuseRoomsRuntime.music)
    resultCode = if (resultData.startsWith("OK")) 0 else 1
}

private fun BroadcastReceiver.sendNotice(intent: Intent) {
    // adb check without waiting for the time: --es name <notice>.
    val n = NoticeControls.named(intent.getStringExtra("name") ?: "")
    if (n == null) { resultData = "ERROR: no such notice"; resultCode = 1 }
    else { MuseRoomsRuntime.sendNoticeNow(n); resultData = "OK: sending ${n.name}"; resultCode = 0 }
}

private fun BroadcastReceiver.browser(intent: Intent) {
    // Debug builds only: Muse's browser actions from adb, to check them without Muse.
    // --es op read|click|type|scroll|back, --ei id N, --es text T, --ez submit true, --es direction down
    val params = JSONObject()
    intent.extras?.keySet()?.filter { it != "op" }?.forEach { k -> params.put(k, intent.extras?.get(k)) }
    val pending = goAsync()
    kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch {
        try {
            val r = BrowserActions(BrowserControls).perform(intent.getStringExtra("op") ?: "read", params)
            pending.resultCode = 0
            pending.resultData = r.toString().take(6000)
        } catch (e: Exception) {
            pending.resultCode = 1
            pending.resultData = "ERROR: ${e.message}"
        } finally { pending.finish() }
    }
}

private fun BroadcastReceiver.openMuse(intent: Intent) {
    // adb check without Muse: --es url <address, muse.ai path or words>, or --ez close true.
    if (intent.getBooleanExtra("close", false)) {
        SpaceControls.close()
        resultData = "OK: closed"
    } else {
        val url = runCatching { WebAddress.of(intent.getStringExtra("url") ?: "") }.getOrNull()
        if (url == null) { resultCode = 1; resultData = "ERROR: http(s) pages only"; return }
        SpaceControls.show(url)
        resultData = "OK: $url"
    }
    resultCode = 0
}
