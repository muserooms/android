package io.github.muserooms.sensor

import android.app.Application
import android.content.Context
import android.provider.Settings
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.MuseReads
import io.github.muserooms.ask.refuses
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/** The light, the screen and the owner's nearness, and what is kept of them. */
@RunWith(RobolectricTestRunner::class)
class SensorsTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private var context: Context? = null
    private var seen: OwnerSeen? = null
    private val sensors = Sensors({ context }, CoroutineScope(Dispatchers.Unconfined), { seen }) { false }

    @Test fun beforeTheAppIsThereNothingIsMeasured() {
        sensors.start()
        assertNull(runBlocking { sensors.now() })
        assertNull(runBlocking { sensors.light() })
    }

    @Test fun aReadingHasTheScreenAndWhereTheOwnerIs() {
        context = app
        Settings.System.putInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 51)
        seen = OwnerSeen("near", -60)
        val reading = runBlocking { sensors.now() }!!
        assertEquals(20, reading.screen)
        assertEquals("near" to -60, reading.owner to reading.dbm)
    }

    /** Neither the one of now nor the one from before it was encrypted. */
    @Test fun aNewOwnerDoesNotGetTheLog() {
        context = app
        sensors.start()
        val kept = listOf(Sensors.LOG_FILE, Sensors.PLAIN_LOG_FILE).map { File(app.filesDir, it).apply { writeText("of theirs") } }
        runBlocking { LightFeature({ sensors }) { MuseReadGate() }.forgetOwner(app) }
        assertEquals(emptyList<File>(), kept.filter { it.exists() })
        assertTrue(sensors.logging.value)
    }

    @Test fun withoutTheOwnersYesMuseGetsNeitherTheLightNorItsLog() {
        context = app
        val gate = MuseReadGate()
        gate.refuses(MuseReads.LIGHT) { LightCommands(sensors, gate).now() }
        gate.refuses(MuseReads.LIGHT) { LightCommands(sensors, gate).log() }
    }

    @Test fun theOwnersChoiceIsThereAfterARestart() {
        context = app
        sensors.start()
        sensors.setLogging(false)
        val again = Sensors({ app }, CoroutineScope(Dispatchers.Unconfined), { null }) { false }.apply { start() }
        assertFalse(again.logging.value)
    }
}
