package io.github.muserooms.command

import io.github.muserooms.base.QuickStep
import io.github.muserooms.muse.protocol.CommandFailure
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceStepsTest {
    private val ran = mutableListOf<String>()
    private val device = object : QuickStep.Device {
        override val context = null
        override fun command(name: String, params: JSONObject) { ran += "$name $params" }
    }
    private fun step(command: String) = testFeatures().quickSteps.single { it.command == command }

    @Test fun eachCommandIsOfferedOnce() {
        val names = testFeatures().quickSteps.map { it.command }
        assertEquals(names.distinct(), names)
    }

    @Test fun someOnlyCloseTheConversationWhenMuseRunsThem() {
        assertEquals(setOf("media.play_item", "phone.hang_up"), testFeatures().quickSteps.filterNot { it.inPhrases }.map { it.command }.toSet())
    }

    @Test fun aCommandWithoutAWayOfItsOwnRunsAsMusesCommand() {
        step("media.next").run(device, JSONObject())
        step("audio.set_volume").run(device, JSONObject().put("percent", 30))
        assertEquals(listOf("media.next {}", """audio.set_volume {"percent":30}"""), ran)
    }

    @Test fun nothingRunsWithoutTheApp() {
        step("audio.volume_up").run(device, JSONObject())
        step("display.brightness_down").run(device, JSONObject())
        assertTrue(ran.isEmpty())
    }

    @Test fun aLevelNeedsAPercentage() {
        for (command in listOf("audio.set_volume", "display.set_brightness")) {
            step(command).check(JSONObject().put("percent", 0))
            step(command).check(JSONObject().put("percent", 100))
            for (wrong in listOf(JSONObject(), JSONObject().put("percent", 101), JSONObject().put("percent", -1))) {
                assertEquals("invalid_params", assertThrows(CommandFailure::class.java) { step(command).check(wrong) }.code)
            }
        }
    }

    @Test fun theVolumeMovesByAFifthOrATenthAndStaysInRange() {
        assertEquals(70, DeviceSteps.nextVolume(index = 15, max = 30, up = true, little = false))
        assertEquals(40, DeviceSteps.nextVolume(index = 15, max = 30, up = false, little = true))
        assertEquals(100, DeviceSteps.nextVolume(index = 29, max = 30, up = true, little = false))
        assertEquals(0, DeviceSteps.nextVolume(index = 2, max = 30, up = false, little = false))
        // Few steps: still one of them.
        assertEquals(60, DeviceSteps.nextVolume(index = 2, max = 5, up = true, little = true))
    }

    @Test fun theBrightnessNeverGoesDark() {
        assertEquals(75, DeviceSteps.nextBrightness(level = 128, up = true, little = false))
        assertEquals(40, DeviceSteps.nextBrightness(level = 128, up = false, little = true))
        assertEquals(1, DeviceSteps.nextBrightness(level = 10, up = false, little = false))
        assertEquals(100, DeviceSteps.nextBrightness(level = 250, up = true, little = false))
        assertFalse(DeviceSteps.nextBrightness(level = 0, up = false, little = true) < 1)
    }
}
