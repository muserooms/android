package io.github.muserooms.kiosk

import android.content.Context
import android.content.IntentSender
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import kotlinx.coroutines.delay
import java.io.File
import java.security.MessageDigest

/** Puts a newer version of this app on the device, from a file. */
internal interface AppInstaller {
    /** Whether it can, without a question nobody may be there to answer. */
    val allowed: Boolean

    /** Null when the APK is this app, newer, and signed with the same certificate; else what is wrong. */
    fun problem(apk: File): String?

    /** Installs [apk] once nothing is [busy]. The system tells [answer] how it went, unless the app is replaced and restarts. */
    suspend fun install(apk: File, busy: () -> Boolean, answer: (sessionId: Int) -> IntentSender)
}

/** [AppInstaller] for the app that is the device owner itself: Android installs for it without a question ([DeviceOwner]). */
internal class OwnerInstaller(private val ctx: Context) : AppInstaller {
    override val allowed get() = DeviceOwner.isThisApp(ctx)

    override fun problem(apk: File): String? {
        val pm = ctx.packageManager
        val flags = PackageManager.GET_SIGNING_CERTIFICATES
        val candidate = pm.getPackageArchiveInfo(apk.absolutePath, flags) ?: return "not an APK"
        if (candidate.packageName != ctx.packageName) return "another app (${candidate.packageName})"
        val installed = pm.getPackageInfo(ctx.packageName, flags)
        if (candidate.longVersionCode <= installed.longVersionCode) return "not a newer version code"
        val a = certificates(candidate)
        if (a.isEmpty() || a != certificates(installed)) return "signed with another certificate"
        return null
    }

    private fun certificates(p: PackageInfo): Set<String> {
        val info = p.signingInfo ?: return emptySet()
        val sigs = if (info.hasMultipleSigners()) info.apkContentsSigners else info.signingCertificateHistory
        return sigs.orEmpty().map { s ->
            MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    /**
     * Writes [apk] into an installer session and commits it. Writing takes a few seconds, so [busy] is
     * asked again just before the commit: a call that started meanwhile is not cut. A session that
     * fails on the way is abandoned.
     */
    override suspend fun install(apk: File, busy: () -> Boolean, answer: (sessionId: Int) -> IntentSender) {
        val installer = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(ctx.packageName)
            setSize(apk.length())
        }
        val id = installer.createSession(params)
        val session = installer.openSession(id)
        try {
            apk.inputStream().use { input ->
                session.openWrite("base.apk", 0, apk.length()).use { out ->
                    input.copyTo(out)
                    session.fsync(out)
                }
            }
            while (busy()) delay(IDLE_POLL_MS)
            session.commit(answer(id))
            session.close()
        } catch (e: Throwable) {
            runCatching { session.abandon() }
            throw e
        }
    }

    private companion object {
        const val IDLE_POLL_MS = 30_000L
    }
}
