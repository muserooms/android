package io.github.muserooms.base

import android.content.Context

/**
 * The time, or null while the clock is not right: an Echo Show has no battery, so after a power cut it starts at a
 * date long past, until the network tells the time. This app was not there yet at that date.
 */
internal class RightClock(private val installedAt: () -> Long, private val clock: () -> Long = System::currentTimeMillis) {
    fun now(): Long? = clock().takeIf { it >= installedAt() }
}

/** When this app was installed or updated, in epoch ms; 0 when that cannot be told. */
internal fun Context.installedAt(): Long = runCatching { packageManager.getPackageInfo(packageName, 0).lastUpdateTime }.getOrDefault(0L)
