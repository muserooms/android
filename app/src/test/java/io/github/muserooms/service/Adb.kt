package io.github.muserooms.service

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Looper
import io.github.muserooms.admin.ADMIN_COMMANDS
import org.robolectric.Shadows.shadowOf

/** A computer that asks the running [app] over ADB. */
internal class Adb(private val app: Application) {
    private val receiver = AdminCommandReceiver().also { r -> app.registerReceiver(r, IntentFilter().apply { ADMIN_COMMANDS.keys.forEach(::addAction) }) }

    /** What ADB prints: 0 and what happened, or 1 and why not. [meanwhile] is done again and again until then. */
    operator fun invoke(action: String, meanwhile: () -> Unit = {}, extras: Intent.() -> Unit = {}): Pair<Int, String?> {
        var answer: Pair<Int, String?>? = null
        val end = object : BroadcastReceiver() { override fun onReceive(context: Context, intent: Intent) { answer = resultCode to resultData } }
        app.sendOrderedBroadcast(Intent("io.github.muserooms.ACTION_$action").setPackage(app.packageName).apply(extras), null, end, null, 7, null, null)
        until { meanwhile(); answer != null }
        return answer!!
    }

    /** Waits for what another thread does. */
    fun until(done: () -> Boolean) {
        val end = System.nanoTime() + 10_000_000_000L
        while (!done()) { check(System.nanoTime() < end) { "it did not happen" }; shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5) }
    }

    fun end() = app.unregisterReceiver(receiver)
}
