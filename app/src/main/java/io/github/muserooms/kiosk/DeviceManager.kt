package io.github.muserooms.kiosk

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.UserManager
import android.util.Log
import io.github.muserooms.base.AppScreen

/** Who holds the device to MuseRooms. Today that is this app itself; the kiosk does not depend on it. */
internal interface DeviceManager {
    /** Whether it manages this device at all: on a phone nobody does. */
    val manages: Boolean

    /** Only MuseRooms and the system Settings can be used from now on. */
    fun hold()

    /** Undoes [hold]. */
    fun letGo()

    /** Gives the device up for good. */
    fun resign()
}

/** [DeviceManager] for the app that is Android's device owner ([DeviceOwner]). */
internal class ThisAppManages(private val ctx: Context) : DeviceManager {
    override val manages get() = DeviceOwner.isThisApp(ctx)

    override fun hold() = policies { d, a ->
        d.setLockTaskPackages(a, arrayOf(ctx.packageName, Kiosk.SETTINGS_PACKAGE))
        d.setLockTaskFeatures(a, DevicePolicyManager.LOCK_TASK_FEATURE_NONE)
        d.setKeyguardDisabled(a, true)
        d.setStatusBarDisabled(a, true)
        val home = IntentFilter(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addCategory(Intent.CATEGORY_DEFAULT)
        }
        d.addPersistentPreferredActivity(a, home, AppScreen.component(ctx))
        RESTRICTIONS.forEach { d.addUserRestriction(a, it) }
    }

    override fun letGo() = policies { d, a ->
        RESTRICTIONS.forEach { d.clearUserRestriction(a, it) }
        // Removing this app from the allowlist ends lock task for its task.
        d.setLockTaskPackages(a, arrayOf())
        d.setStatusBarDisabled(a, false)
        d.setKeyguardDisabled(a, false)
        d.clearPackagePersistentPreferredActivities(a, ctx.packageName)
    }

    override fun resign() { DeviceOwner.policies(ctx)?.clearDeviceOwnerApp(ctx.packageName) }

    private fun policies(change: (DevicePolicyManager, ComponentName) -> Unit) {
        if (!manages) return
        try {
            change(DeviceOwner.policies(ctx) ?: return, DeviceOwner.admin(ctx))
        } catch (e: SecurityException) {
            Log.w("MuseRoomsKiosk", "policies not changed", e)
        }
    }

    private companion object {
        /**
         * What nobody may do from Settings while the kiosk is on. Debugging is not on the list: setting
         * DISALLOW_DEBUGGING_FEATURES turns ADB off at once, and ADB is how the owner manages the device.
         * Unknown sources do not cover ADB installs.
         */
        val RESTRICTIONS = listOf(
            UserManager.DISALLOW_FACTORY_RESET,
            UserManager.DISALLOW_SAFE_BOOT,
            UserManager.DISALLOW_ADD_USER,
            UserManager.DISALLOW_USER_SWITCH,
            UserManager.DISALLOW_INSTALL_UNKNOWN_SOURCES,
        )
    }
}
