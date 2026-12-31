package io.github.muserooms.kiosk

import android.app.Activity
import android.app.ActivityManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.provider.Settings
import android.util.Log
import io.github.muserooms.base.AppScreen

/**
 * Kiosk mode: while the device is managed ([DeviceManager]) and the kiosk is enabled, the screen is locked to
 * MuseRooms and the system Settings app (lock task). Home, recents, the notification shade, the
 * power menu and the keyguard are off, and MuseRooms is the home app.
 *
 * The kiosk can only be released from ADB (see AdminCommandReceiver): KIOSK_OFF, KIOSK_ON,
 * KIOSK_REMOVE_OWNER.
 */
internal class Kiosk(private val prefs: SharedPreferences, private val manager: DeviceManager, private val showApp: () -> Unit) {
    /** The app's screen, which can lock itself to the device. */
    interface Screen {
        /** Android lets it, because whoever manages the device said so. Without that it would ask the person there. */
        val mayLock: Boolean
        val locked: Boolean
        fun lock()
    }

    private var enabled: Boolean
        get() = prefs.getBoolean(KEY_ENABLED, true)
        set(on) { prefs.edit().putBoolean(KEY_ENABLED, on).commit() }

    // Each policy call rewrites device_policies.xml; once per process is enough on resume.
    private var heldOnResume = false

    /** Each time the screen comes to the front: locks it when the kiosk is on. */
    fun enter(screen: Screen) {
        if (!enabled) return
        if (manager.manages && !heldOnResume) {
            manager.hold()
            heldOnResume = true
        }
        if (screen.mayLock && !screen.locked) screen.lock()
    }

    fun turnOn(): String {
        if (!manager.manages) return NOT_MANAGED
        enabled = true
        manager.hold()
        showApp()
        return "OK: kiosk on"
    }

    fun turnOff(): String {
        if (!manager.manages) return NOT_MANAGED
        enabled = false
        manager.letGo()
        return "OK: kiosk off (device owner kept)"
    }

    fun removeOwner(): String {
        if (!manager.manages) return "OK: not device owner"
        enabled = false
        manager.letGo()
        return try {
            manager.resign()
            "OK: device owner removed"
        } catch (e: Exception) {
            "ERROR: ${e.message}"
        }
    }

    companion object {
        private const val TAG = "MuseRoomsKiosk"
        private const val KEY_ENABLED = "enabled"
        private const val NOT_MANAGED = "ERROR: not device owner"
        const val SETTINGS_PACKAGE = "com.android.settings"

        @Volatile private var one: Kiosk? = null

        /** The kiosk of this device. */
        fun of(context: Context): Kiosk = one ?: synchronized(this) {
            one ?: context.applicationContext.let { app ->
                Kiosk(app.getSharedPreferences("kiosk", Context.MODE_PRIVATE), ThisAppManages(app)) { app.startActivity(AppScreen.intent(app)) }
            }.also { one = it }
        }

        /** Opens the system Settings app (allowed inside the kiosk). */
        fun openSystemSettings(activity: Activity): Boolean = try {
            activity.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: Exception) {
            Log.w(TAG, "open settings failed", e)
            false
        }
    }

    /** [Screen] for [activity]. */
    class ActivityScreen(private val activity: Activity) : Screen {
        override val mayLock get() = activity.getSystemService(DevicePolicyManager::class.java)?.isLockTaskPermitted(activity.packageName) == true
        override val locked get() = activity.getSystemService(ActivityManager::class.java)?.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
        override fun lock() {
            try {
                activity.startLockTask()
            } catch (e: Exception) {
                Log.w(TAG, "startLockTask failed", e)
            }
        }
    }
}
