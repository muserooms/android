package io.github.muserooms.update

import io.github.muserooms.FakeContext
import java.io.File
import org.junit.After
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

    @After fun asAtFirst() = AppUpdater.load(FakeContext(temp.newFolder()))

    @Test fun theOwnersChoiceOutlivesARestart() {
        AppUpdater.load(app)
        assertTrue(AppUpdater.autoOn.value)
        assertEquals(UpdateTimes.DEFAULT_HOUR, AppUpdater.autoHour.value)
        AppUpdater.setAutoOn(false)
        AppUpdater.setAutoHour(23)
        AppUpdater.load(app)
        assertFalse(AppUpdater.autoOn.value)
        assertEquals(23, AppUpdater.autoHour.value)
    }

    @Test fun anHourThatDoesNotExistIsNeverSet() {
        AppUpdater.load(app)
        AppUpdater.setAutoHour(5)
        for (hour in listOf(24, UpdateTimes.OFF)) AppUpdater.setAutoHour(hour)
        assertEquals(5, AppUpdater.autoHour.value)
        // Kept by an older version.
        app.prefs("app_update").putInt("auto_hour", 24)
        AppUpdater.load(app)
        assertEquals(UpdateTimes.DEFAULT_HOUR, AppUpdater.autoHour.value)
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
        AppUpdater.load(app)
        assertFalse(half.exists())
    }
}
