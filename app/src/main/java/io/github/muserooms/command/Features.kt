package io.github.muserooms.command

import android.content.Context
import android.util.Log
import io.github.muserooms.ask.AllowedFeature
import io.github.muserooms.base.Feature
import io.github.muserooms.base.FeatureScope
import io.github.muserooms.base.QuickStep
import io.github.muserooms.browser.BrowserFeature
import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.notice.scheduled.NoticeFeature
import io.github.muserooms.phone.PhoneFeature
import io.github.muserooms.room.SceneFeature
import io.github.muserooms.sensor.LightFeature
import io.github.muserooms.talk.pictures.PictureFeature
import io.github.muserooms.talk.quick.QuickActionFeature
import io.github.muserooms.wake.WakeWordFeature
import io.github.muserooms.widget.WidgetFeature
import java.io.File

/** Everything the room can do for Muse. The rest of the app goes through this only. [all] is in the order Muse gets the commands. */
internal class Features(val all: List<Feature>, private val deviceSteps: List<QuickStep> = emptyList()) {
    val topics: List<String> get() = all.mapNotNull { it.topic }

    fun guide(topic: String): String? = all.find { it.topic == topic }?.guide()

    val quickSteps: List<QuickStep> get() = deviceSteps + all.flatMap { it.quickSteps }

    fun ownerFiles(filesDir: File): List<File> = all.flatMap { it.ownerFiles(filesDir) }

    fun load(context: Context) {
        for (f in all) apart(f, "loaded", Unit) { f.load(context) }
    }

    fun commands(scope: FeatureScope): List<Command> =
        all.flatMap { f -> apart(f, "offered to Muse", emptyList()) { f.commands(scope) } }

    /** One feature that fails does not take the others with it. */
    private fun <T> apart(feature: Feature, what: String, without: T, step: () -> T): T = try {
        step()
    } catch (e: Exception) {
        Log.e("MuseRooms", "${feature.javaClass.simpleName} is not $what: ${e.javaClass.simpleName}")
        without
    }

    companion object {
        /** Those of the app. A new feature is one more line here. */
        fun of(home: FeatureHome): Features {
            lateinit var features: Features
            features = Features(listOf(
                AllowedFeature { home.readGate },
                PictureFeature,
                SceneFeature { home.scene },
                WidgetFeature({ home.widgets }, home::ran),
                NoticeFeature { home.scheduled },
                BrowserFeature { home.pages },
                QuickActionFeature({ home.quickActions }) { features.quickSteps },
                PhoneFeature({ home.phone }, { home.notices }, { home.nearby }, { home.sensors }, { home.readGate }, home::sendRecording),
                LightFeature({ home.sensors }) { home.readGate },
                WakeWordFeature({ home.wakeWord }, home::deleteOwnWakeWord),
            ), DeviceSteps(home.volume).all)
            return features
        }
    }
}
