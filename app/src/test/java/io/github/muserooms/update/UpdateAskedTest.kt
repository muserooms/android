package io.github.muserooms.update

import android.app.Application
import android.content.Intent
import android.content.pm.PackageInstaller
import io.github.muserooms.service.MuseRoomsRuntime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** An update the owner asked for that is not installed is told to them; one that came by itself fails quietly. */
@RunWith(RobolectricTestRunner::class)
class UpdateAskedTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val updater = AppUpdater({ app }, scope, { false }).apply { start() }
    private var told = 0

    init { scope.launch { updater.notInstalled.collect { told++ } } }

    @After fun done() = scope.cancel()

    private fun installerSays(status: Int) = updater.answered(status, "")

    /** This app does not manage the device here, so it cannot install. */
    @Test
    fun `asked for and not installed, the owner is told once`() {
        runBlocking { updater.updateAsked() }
        assertEquals(1, told)
        assertEquals(false, updater.working.value)
        installerSays(PackageInstaller.STATUS_FAILURE)
        assertEquals("that was another one", 1, told)
    }

    @Test
    fun `one that came by itself says nothing, whatever the installer answers`() {
        for (status in listOf(PackageInstaller.STATUS_SUCCESS, PackageInstaller.STATUS_FAILURE, PackageInstaller.STATUS_PENDING_USER_ACTION)) installerSays(status)
        assertEquals(0, told)
    }

    /** Android gives its answer to the receiver, which the manifest names. */
    @Test
    fun `the answer reaches the updater of the app`() {
        fun fieldOfApp(name: String) = AppUpdater::class.java.getDeclaredField(name).apply { isAccessible = true }
        fieldOfApp("asked").set(MuseRoomsRuntime.updater, true)
        AppUpdater.StatusReceiver().onReceive(app, Intent().putExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_SUCCESS))
        assertEquals("this app goes on until Android replaces it", true, fieldOfApp("asked").get(MuseRoomsRuntime.updater))
        AppUpdater.StatusReceiver().onReceive(app, Intent())
        assertEquals("told", false, fieldOfApp("asked").get(MuseRoomsRuntime.updater))
    }
}
