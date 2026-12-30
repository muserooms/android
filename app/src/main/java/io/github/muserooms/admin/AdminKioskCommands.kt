package io.github.muserooms.admin

import android.content.BroadcastReceiver
import android.content.Context
import io.github.muserooms.service.OwnerPin

/** The kiosk and the settings PIN from ADB. */
internal val KIOSK_ADMIN: Map<String, AdminCommand> = mapOf(
    "io.github.muserooms.ACTION_KIOSK_ON" to AdminCommand { context, _ -> kioskOn(context) },
    "io.github.muserooms.ACTION_KIOSK_OFF" to AdminCommand { context, _ -> kioskOff(context) },
    "io.github.muserooms.ACTION_KIOSK_REMOVE_OWNER" to AdminCommand { context, _ -> removeOwner(context) },
    "io.github.muserooms.ACTION_RESET_PIN" to AdminCommand { context, _ -> resetPin(context) },
)

private fun BroadcastReceiver.kioskOn(context: Context) {
    resultData = io.github.muserooms.kiosk.Kiosk.turnOn(context)
    resultCode = if (resultData.startsWith("OK")) 0 else 1
}

private fun BroadcastReceiver.kioskOff(context: Context) {
    resultData = io.github.muserooms.kiosk.Kiosk.turnOff(context)
    resultCode = if (resultData.startsWith("OK")) 0 else 1
}

private fun BroadcastReceiver.removeOwner(context: Context) {
    resultData = io.github.muserooms.kiosk.Kiosk.removeOwner(context)
    resultCode = if (resultData.startsWith("OK")) 0 else 1
}

private fun BroadcastReceiver.resetPin(context: Context) {
    // For an owner who forgot the settings PIN: needs ADB, like every action here.
    OwnerPin.of(context).clear()
    resultCode = 0
    resultData = "OK: settings PIN removed"
}
