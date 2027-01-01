package io.github.muserooms.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.SystemClock
import android.util.Log
import io.github.muserooms.BuildConfig
import io.github.muserooms.base.CallDiagnostics
import io.github.muserooms.kiosk.AppInstaller
import io.github.muserooms.kiosk.OwnerInstaller
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps the app up to date from the repository's GitHub Releases, without a computer.
 *
 * Now and then it reads the latest release; a newer one shows on the standby screen ([available]).
 * It installs when the owner taps Update in the settings, or by itself at the hour the owner set
 * ([UpdateTimes]). [Releases] finds and downloads it. The APK is installed only when the checksum
 * matches, the package is this app, the version code is higher and the signing certificate is the
 * one this app is signed with. It installs only when nothing would be cut off ([UpdateMoment]); as the device owner the app
 * installs without asking. After the install, `BootReceiver` starts the new version
 * (MY_PACKAGE_REPLACED).
 */
internal object AppUpdater {
    private const val TAG = "AppUpdater"
    private const val INSTALLING = "installing"
    private const val IDLE_POLL_MS = 30_000L
    private const val STATUS_ACTION = "io.github.muserooms.UPDATE_STATUS"

    /** A newer version and the day it was released ("2026-12-28", or empty). */
    data class Found(val version: String, val date: String)

    private val times = UpdateTimes()
    /** Whether a newer release installs by itself every day at [autoHour]. */
    val autoOn: StateFlow<Boolean> get() = times.on
    /** The hour (0-23) a newer release installs by itself while [autoOn]. */
    val autoHour: StateFlow<Int> get() = times.hour
    private val _available = MutableStateFlow<Found?>(null)
    /** The newer version found by the last check, shown on the standby screen. */
    val available: StateFlow<Found?> = _available
    private val _working = MutableStateFlow(false)
    /** True while it checks, downloads or installs. */
    val working: StateFlow<Boolean> = _working
    private val _notInstalled = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** The update the owner asked for ended without installing. */
    val notInstalled: SharedFlow<Unit> = _notInstalled
    /** The owner asked for the update that runs, so its end is told. */
    @Volatile private var asked = false
    private var appContext: Context? = null
    /** Who puts the new version on the device. */
    var installer: (Context) -> AppInstaller = ::OwnerInstaller
    private val running = Mutex()
    private var loop: Job? = null

    fun load(ctx: Context) {
        appContext = ctx.applicationContext
        times.load(ctx)
        File(ctx.cacheDir, "update").deleteRecursively()
    }

    fun setAutoOn(on: Boolean) = times.setOn(on)

    fun setAutoHour(hour: Int) = times.setHour(hour)

    /** Whether this app can update itself: a release build that is the device owner. */
    fun canUpdate(): Boolean = !BuildConfig.DEBUG && appContext?.let { installer(it).allowed } == true

    /** Checks and installs by itself from now on, see [AutoUpdate]. */
    fun start(scope: CoroutineScope, busy: () -> Boolean) {
        if (loop != null) return
        // A debug build is signed with another key: a release could never replace it.
        if (BuildConfig.DEBUG) return
        loop = scope.launch { AutoUpdate(auto(busy)).run() }
    }

    private fun auto(busy: () -> Boolean) = object : AutoUpdate.Room {
        override val hour get() = times.installsAt
        override var doneDay by times::doneDay
        override fun now(): LocalDateTime = LocalDateTime.now()
        override fun clock() = System.currentTimeMillis()
        override fun elapsed() = SystemClock.elapsedRealtime()
        override suspend fun check() { AppUpdater.check() }
        override suspend fun update() { AppUpdater.update(busy) }
        override fun note(text: String) { AppUpdater.note(text) }
    }

    private val releases = UpdateCheck(::askGitHub)

    /** The latest release when it is newer, or null, see [UpdateCheck]; sets [available]. */
    suspend fun check(): Releases.Release? = releases.latest()

    /** How long until GitHub may be asked again; 0 when it may now. */
    fun checkAgainInMs(): Long = releases.againInMs()

    private fun askGitHub(): Releases.Release? {
        _working.value = true
        return try {
            val newer = Releases.latest()
            _available.value = newer?.let { Found(it.version, it.date) }
            if (newer != null) note("found ${newer.version}")
            newer
        } catch (e: IOException) {
            note("check failed: ${e.message}")
            throw e
        } finally { _working.value = running.isLocked }
    }

    /** [update] because the owner asked: when it ends without an install, [notInstalled] tells. */
    suspend fun updateAsked(busy: () -> Boolean) {
        asked = true
        val said = try { update(busy) } catch (e: CancellationException) { throw e } catch (e: Exception) { note("update failed: ${e.message}") }
        if (!said.startsWith(INSTALLING)) tellNotInstalled()
    }

    private fun tellNotInstalled() {
        if (asked) _notInstalled.tryEmit(Unit)
        asked = false
    }

    /** Installs a valid newer release, if there is one. Returns what happened. */
    suspend fun update(busy: () -> Boolean): String = running.withLock {
        _working.value = true
        try { doUpdate(busy) } finally { _working.value = false }
    }

    private suspend fun doUpdate(busy: () -> Boolean): String {
        val ctx = appContext ?: return "not ready"
        val installer = installer(ctx)
        if (!installer.allowed) return note("skipped: not the device owner, so it cannot install by itself")
        val release = check() ?: return "up to date (${BuildConfig.VERSION_NAME})"
        _working.value = true
        val apk = File(File(ctx.cacheDir, "update"), "update.apk")
        try {
            val problem = Releases.fetch(release, apk) ?: installer.problem(apk)
            if (problem != null) return note("${release.version}: $problem")
            // Never in the middle of something: the install restarts the app.
            while (busy()) delay(IDLE_POLL_MS)
            note("$INSTALLING ${release.version}")
            installer.install(apk, busy) { id -> statusSender(ctx, id) }
            return "$INSTALLING ${release.version}"
        } finally {
            // The installer has its own copy once the session is committed.
            apk.delete()
        }
    }

    private fun note(text: String): String {
        Log.i(TAG, text)
        CallDiagnostics.note("update $text")
        return text
    }

    private fun statusSender(ctx: Context, id: Int): IntentSender {
        val status = Intent(STATUS_ACTION).setPackage(ctx.packageName)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
        return PendingIntent.getBroadcast(ctx, id, status, flags).intentSender
    }

    /** The installer's answer. Success is not seen here: the app is replaced and restarts. */
    class StatusReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
            if (status == PackageInstaller.STATUS_SUCCESS) return
            val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
            // Not the device owner any more: the system asks the user. Never prompt on the kiosk.
            if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                note("install needs the user; skipped")
                tellNotInstalled()
                return
            }
            note("install failed ($status) $message")
            tellNotInstalled()
        }
    }
}
