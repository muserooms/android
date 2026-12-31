package io.github.muserooms.ui.setup

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.PackageManager
import android.os.Build

/** What Android asks the person for before the app can listen and pair. */
internal object AppPermissions {
    private const val REQUEST = 2001

    /** Asks for what is missing; false when nothing is. The answer comes to [Activity.onRequestPermissionsResult]. */
    fun ask(activity: Activity): Boolean {
        val missing = needed(Build.VERSION.SDK_INT).filter { activity.checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) return false
        activity.requestPermissions(missing.toTypedArray(), REQUEST)
        return true
    }

    /** Those that Android [sdk] knows. */
    @SuppressLint("InlinedApi")
    internal fun needed(sdk: Int): List<String> = buildList {
        add(Manifest.permission.RECORD_AUDIO)
        if (sdk >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        if (sdk >= Build.VERSION_CODES.S) {
            add(Manifest.permission.BLUETOOTH_ADVERTISE)
            add(Manifest.permission.BLUETOOTH_CONNECT)
        }
    }
}
