package io.github.muserooms.ui.settings

import android.app.Activity
import android.os.SystemClock
import android.provider.Settings
import io.github.muserooms.R
import io.github.muserooms.ask.CommandPermissions
import io.github.muserooms.service.MediaAccessService
import io.github.muserooms.service.MuseRoomsRuntime
import io.github.muserooms.ui.OnScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** A command that needs a permission opens the page where the owner gives it. */
@RunWith(RobolectricTestRunner::class)
class CommandSettingsTest {
    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val told = mutableListOf<String>()
    private val settings = CommandSettings(activity, scope) { told += it }
    private val permissions = MuseRoomsRuntime.commandPermissions

    @After
    fun done() {
        settings.paused()
        scope.cancel()
    }

    private fun open(command: String): Boolean = permissions.openSettings!!(CommandPermissions.Pending(command, null, "owner", 0L))

    @Test
    fun `brightness and music each open their own page of Android`() {
        settings.resumed()
        assertTrue(open("display.set_brightness"))
        val brightness = shadowOf(activity).nextStartedActivity
        assertEquals(Settings.ACTION_MANAGE_WRITE_SETTINGS, brightness.action)
        assertEquals("package:${activity.packageName}", brightness.dataString)
        assertTrue(open("media.play"))
        val music = shadowOf(activity).nextStartedActivity
        assertEquals(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS, music.action)
        assertTrue(MediaAccessService::class.java.name in music.getStringExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME)!!)
    }

    @Test
    fun `back from Android's page the command runs once, and the owner reads how it went`() {
        settings.resumed()
        permissions.request("media.play", JSONObject(), "someone", SystemClock.elapsedRealtime())
        settings.paused()
        settings.resumed()
        val screen = OnScreen(activity)
        screen.until { told.isNotEmpty() }
        assertEquals("nobody is paired here", listOf(activity.getString(R.string.perm_unpaired)), told)
        settings.resumed(); screen.pass(1_000)
        assertEquals("only once", 1, told.size)
    }

    @Test
    fun `where Android has no such page nothing waits for the owner`() {
        shadowOf(activity.application).checkActivities(true)
        settings.resumed()
        assertFalse(open("media.play"))
        assertEquals("unavailable", permissions.request("media.play", JSONObject(), "someone", SystemClock.elapsedRealtime()).code)
        assertNull(permissions.takeOnReturn())
    }

    @Test
    fun `nothing opens over another app, and coming back without a command says nothing`() {
        settings.resumed()
        settings.paused()
        assertNull(permissions.openSettings)
        assertEquals(emptyList<String>(), told)
    }
}
