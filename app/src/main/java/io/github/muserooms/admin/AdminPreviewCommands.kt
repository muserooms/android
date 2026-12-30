package io.github.muserooms.admin

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.muserooms.service.MuseRoomsRuntime

/** Sample screens and the display language from ADB. */
internal val PREVIEW_ADMIN: Map<String, AdminCommand> = mapOf(
    "io.github.muserooms.ACTION_PREVIEW_LOCALE" to AdminCommand(debugOnly = true) { context, intent -> previewLocale(context, intent) },
    "io.github.muserooms.ACTION_PREVIEW_UI" to AdminCommand { _, intent -> previewUi(intent) },
)

private fun BroadcastReceiver.previewLocale(context: Context, intent: Intent) {
    // Debug builds only: --es locale en|ja (empty: the device's). The app restarts to apply it.
    val tag = intent.getStringExtra("locale").orEmpty()
    PreviewLocale.set(context, tag)
    resultCode = 0
    resultData = "OK: locale=${tag.ifEmpty { "device" }}; the app restarts"
    // The language is read when the app starts: end the process; the home screen brings it back.
    android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ android.os.Process.killProcess(android.os.Process.myPid()) }, 500)
}

private fun BroadcastReceiver.previewUi(intent: Intent) {
    val mode = intent.getStringExtra("mode") ?: "reset"
    MuseRoomsRuntime.applyUiPreview(mode)
    resultCode = 0
    resultData = "OK: preview=$mode"
}
