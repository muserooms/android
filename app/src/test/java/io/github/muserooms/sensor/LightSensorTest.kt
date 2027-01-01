package io.github.muserooms.sensor

import android.app.Application
import android.hardware.Sensor
import android.hardware.SensorManager
import android.os.Looper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.SensorEventBuilder
import org.robolectric.shadows.ShadowSensor

@RunWith(RobolectricTestRunner::class)
class LightSensorTest {
    private val app: Application = RuntimeEnvironment.getApplication()
    private val sensors = shadowOf(app.getSystemService(SensorManager::class.java))
    private val light = ShadowSensor.newInstance(Sensor.TYPE_LIGHT)

    @Test
    fun `the first value counts, and the sensor is let go`() {
        sensors.addSensor(light)
        val read = CoroutineScope(Dispatchers.Unconfined).async { LightSensor.read(app) }
        assertFalse(read.isCompleted)
        for (lux in listOf(41.6f, 90f)) sensors.sendSensorEventToListeners(SensorEventBuilder.newBuilder().setSensor(light).setValues(floatArrayOf(lux)).build())
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(42, runBlocking { read.await() })
        assertTrue(sensors.listeners.isEmpty())
    }

    @Test
    fun `without a sensor there is no value`() = assertNull(runBlocking { LightSensor.read(app) })
}
