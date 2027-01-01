package io.github.muserooms.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/** The light around the Echo Show, read only when asked for. */
internal object LightSensor {
    private const val WAIT_MS = 2_000L

    /** In lux; null when there is no sensor or it does not answer. */
    suspend fun read(context: Context): Int? {
        val manager = context.getSystemService(SensorManager::class.java) ?: return null
        val sensor = manager.getDefaultSensor(Sensor.TYPE_LIGHT) ?: return null
        val lux = CompletableDeferred<Int>()
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) { event.values.firstOrNull()?.let { lux.complete(it.roundToInt()) } }
            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) = Unit
        }
        return try {
            manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL, Handler(Looper.getMainLooper()))
            withTimeoutOrNull(WAIT_MS) { lux.await() }
        } finally {
            manager.unregisterListener(listener)
        }
    }
}
