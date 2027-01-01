package io.github.muserooms.command

import android.content.Context
import android.content.ContextWrapper
import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.service.MuseRoomsRuntime
import java.io.File
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeaturesTest {
    @Test fun everyTopicHasAGuideOfItsOwn() {
        assertEquals(listOf("scene", "widgets", "notices", "browser", "phone", "wakeword"), Features.topics)
        assertEquals(Features.topics.size, Features.topics.map { Features.guide(it) }.distinct().size)
        assertTrue(Features.topics.all { Features.guide(it)!!.isNotBlank() })
        assertNull(Features.guide("nothing"))
    }

    /** Otherwise Muse could not find a guide: the index in the device's guide names each one. */
    @Test fun theDeviceGuideNamesEveryTopic() {
        val index = MuseRoomsRuntime.buildDeviceDescription("test").guide!!
        for (topic in Features.topics) assertTrue(topic, index.contains("\n- $topic: "))
    }

    /** No two features may claim the same command. */
    @Test fun commandNamesAreUnique() {
        val session = LinkSession(noiseHost = "localhost", vmId = "vm", vmAuthToken = "token", device = MuseRoomsRuntime.buildDeviceDescription("test"))
        val names = Features.all.flatMap { it.commands(FeatureScope(session, {}, { null }, FakeHome())) }.map { it.name }
        assertEquals(names.distinct(), names)
    }

    @Test fun aFeatureThatFailsDoesNotTakeTheOthersWithIt() {
        var loaded = false
        fun command(name: String) = Command(name = name, description = "Works.") { JSONObject() }
        val broken = object : Feature {
            override fun load(context: Context) = error("broken")
            override fun commands(scope: FeatureScope): List<Command> = error("broken")
            override suspend fun forgetOwner(context: Context, home: FeatureHome) = Unit
        }
        val works = object : Feature {
            override fun load(context: Context) { loaded = true }
            override fun commands(scope: FeatureScope) = listOf(command("test.works"))
            override suspend fun forgetOwner(context: Context, home: FeatureHome) = Unit
        }
        Features.load(ContextWrapper(null), listOf(broken, works))
        assertTrue(loaded)
        val session = LinkSession(noiseHost = "localhost", vmId = "vm", vmAuthToken = "token", device = MuseRoomsRuntime.buildDeviceDescription("test"))
        assertEquals(listOf("test.works"), Features.commands(FeatureScope(session, {}, { null }, FakeHome()), listOf(broken, works)).map { it.name })
    }

    /** By name, as they are on devices that are in use. */
    @Test fun whatIsKeptOfTheOwnerIsKnown() {
        assertEquals(
            setOf("room", "widgets", "notices.json", "phone_notices.sealed", "phone_notices.json", "app_icons", "voice-samples", "wake-word.sealed",
                "quick-actions.json", "sensors.sealed", "sensors.txt", "chat-pictures"),
            Features.ownerFiles(File("files")).map { it.name }.toSet(),
        )
    }
}
