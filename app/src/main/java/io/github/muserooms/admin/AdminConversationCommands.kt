package io.github.muserooms.admin

import android.content.BroadcastReceiver
import android.content.Intent
import io.github.muserooms.service.AdminCommandReceiver
import io.github.muserooms.service.MuseRoomsRuntime
import io.github.muserooms.talk.Opening

/** The SDK token, pairing, and starting and ending a conversation from ADB. */
internal val CONVERSATION_ADMIN: Map<String, AdminCommand> = mapOf(
    AdminCommandReceiver.ACTION_SET_TOKEN to AdminCommand { _, intent -> setToken(intent) },
    AdminCommandReceiver.ACTION_START_PAIRING to AdminCommand { _, intent -> startPairing(intent) },
    AdminCommandReceiver.ACTION_STOP_PAIRING to AdminCommand { _, _ -> stopPairing() },
    AdminCommandReceiver.ACTION_START_CALL to AdminCommand { _, intent -> startConversation(intent) },
    AdminCommandReceiver.ACTION_HANGUP to AdminCommand { _, _ -> hangUp() },
)

private fun BroadcastReceiver.setToken(intent: Intent) {
    val tok = intent.getStringExtra("token") ?: ""
    val res = MuseRoomsRuntime.setSdkToken(tok)
    resultCode = if (res.isSuccess) 0 else 1
    resultData = if (res.isSuccess) {
        "OK: ${MuseRoomsRuntime.state.value.sdkTokenFingerprint}"
    } else {
        "ERROR: ${res.exceptionOrNull()?.message}"
    }
}

private fun BroadcastReceiver.startPairing(intent: Intent) {
    MuseRoomsRuntime.openSetupStep(2)
    MuseRoomsRuntime.startBlePairing(force = intent.getBooleanExtra("force", false))
    val state = MuseRoomsRuntime.state.value
    resultCode = if (state.pairingWindowOpen) 0 else 1
    resultData = if (state.pairingWindowOpen) "OK: BLE advertising as ${state.bleName}" else state.pairingStatusText
}

private fun BroadcastReceiver.stopPairing() {
    MuseRoomsRuntime.stopBlePairing()
    resultCode = 0
    resultData = "OK: stopped"
}

private fun BroadcastReceiver.startConversation(intent: Intent) {
    val started = AdminCommandReceiver.startCall(intent) { MuseRoomsRuntime.startVoiceCall(Opening.Tap(it)) }
    resultCode = if (started) 0 else 1
    resultData = if (started) "OK: starting call" else "ERROR: invalid thread_id or call unavailable"
}

private fun BroadcastReceiver.hangUp() {
    MuseRoomsRuntime.hangupCall()
    resultCode = 0
    resultData = "OK: hangup"
}
