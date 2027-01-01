package io.github.muserooms.update

import io.github.muserooms.FakeContext
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** When the app updates itself, as the owner set it. */
class UpdateSettingsTest {
    @get:Rule val temp = TemporaryFolder()
    private val app by lazy { FakeContext(temp.root) }

    /** The updater after a start of the app. */
    private fun started() = AppUpdater({ app }, CoroutineScope(Dispatchers.Unconfined), { false }).apply { start() }

    @Test fun theOwnersChoiceOutlivesARestart() {
        var updater = started()
        assertTrue(updater.autoOn.value)
        assertEquals(UpdateTimes.DEFAULT_HOUR, updater.autoHour.value)
        updater.setAutoOn(false)
        updater.setAutoHour(23)
        updater = started()
        assertFalse(updater.autoOn.value)
        assertEquals(23, updater.autoHour.value)
    }

    @Test fun anHourThatDoesNotExistIsNeverSet() {
        val updater = started()
        updater.setAutoHour(5)
        for (hour in listOf(24, UpdateTimes.OFF)) updater.setAutoHour(hour)
        assertEquals(5, updater.autoHour.value)
        // Kept by an older version.
        app.prefs("app_update").putInt("auto_hour", 24)
        assertEquals(UpdateTimes.DEFAULT_HOUR, started().autoHour.value)
    }

    /** Else an update in the set hour, which restarts the app, would be tried again until the hour is over. */
    @Test fun theDayItLastInstalledOutlivesARestart() {
        UpdateTimes().run { load(app); assertNull(doneDay); doneDay = "2026-12-28" }
        assertEquals("2026-12-28", UpdateTimes().run { load(app); doneDay })
    }

    @Test fun turnedOffItHasNoHourButKeepsTheOneThatWasSet() {
        val times = UpdateTimes().apply { load(app); setHour(5); setOn(false) }
        assertEquals(UpdateTimes.OFF, times.installsAt)
        times.setOn(true)
        assertEquals(5, times.installsAt)
    }

    @Test fun aDownloadCutOffByARestartDoesNotStayOnTheDisk() {
        val half = File(app.cacheDir, "update/update.apk").apply { parentFile!!.mkdirs(); writeText("half") }
        started()
        assertFalse(half.exists())
    }
}
