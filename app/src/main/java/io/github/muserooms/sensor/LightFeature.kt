package io.github.muserooms.sensor

import android.content.Context
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.base.Feature
import io.github.muserooms.base.FeatureScope
import java.io.File

/** Its log also holds whether the owner was near. */
internal class LightFeature(private val sensors: () -> Sensors, private val gate: () -> MuseReadGate) : Feature {
    override fun commands(scope: FeatureScope) = LightCommands(sensors(), gate()).commands(scope.checkPaired)
    override fun ownerFiles(filesDir: File) = listOf(Sensors.LOG_FILE, Sensors.PLAIN_LOG_FILE).map { File(filesDir, it) }
    override suspend fun forgetOwner(context: Context) = sensors().forget()
}
