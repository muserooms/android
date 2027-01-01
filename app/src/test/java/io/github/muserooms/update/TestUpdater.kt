package io.github.muserooms.update

import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow

/** The updater of a device that is not ready yet. */
internal fun noUpdates() = AppUpdater({ null }, CoroutineScope(Dispatchers.Unconfined), { false })

/** The updater keeps GitHub's last answer for a minute; a test that needs it to ask anew forgets it. */
internal fun AppUpdater.forgetLastCheck() {
    val releases = AppUpdater::class.java.getDeclaredField("releases").apply { isAccessible = true }.get(this)
    UpdateCheck::class.java.getDeclaredField("lastAnswer").apply { isAccessible = true }.set(releases, null)
}

/** Whether an install has to wait now. */
@Suppress("UNCHECKED_CAST")
internal fun AppUpdater.waits() = (AppUpdater::class.java.getDeclaredField("busy").apply { isAccessible = true }.get(this) as () -> Boolean)()

/** As if the last check had found [found]. */
@Suppress("UNCHECKED_CAST")
internal fun AppUpdater.findsNow(found: AppUpdater.Found?) {
    (AppUpdater::class.java.getDeclaredField("_available").apply { isAccessible = true }.get(this) as MutableStateFlow<AppUpdater.Found?>).value = found
}

/** Where it keeps what the owner chose; null until it is started. */
internal fun AppUpdater.saved(): SharedPreferences? {
    val times = AppUpdater::class.java.getDeclaredField("times").apply { isAccessible = true }.get(this)
    return UpdateTimes::class.java.getDeclaredField("prefs").apply { isAccessible = true }.get(times) as SharedPreferences?
}
