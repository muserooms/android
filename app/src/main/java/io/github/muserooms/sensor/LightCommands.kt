package io.github.muserooms.sensor

import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.MuseReads
import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.muse.protocol.CommandFailure
import org.json.JSONObject

/** The light around the Echo Show and its screen's brightness, for Muse: now, or the last day. Both only with the owner's yes. */
internal class LightCommands(private val sensors: Sensors, private val gate: MuseReadGate) {
    private companion object {
        const val WORDS = "light_lux is the light around the Echo Show (a dark room is below about 10, a lit one about 50 to 500), " +
            "screen_percent how bright its screen is. "
        const val ASKS = "Unless the owner allowed it for good, the Echo Show first asks them on screen, and they answer there or " +
            "by voice (許可, 今後も許可 or 拒否); the call waits up to 40 s for it. Do not call it again while it waits."
    }

    fun commands(guard: () -> Unit): List<Command> = listOf(
        Command(
            name = "light.now",
            description = "Measure the light and the screen's brightness now. " + WORDS + ASKS,
            timeoutMs = 50_000L,
        ) {
            guard()
            now()
        },
        Command(
            name = "light.log",
            description = "The light and the screen's brightness every 10 minutes over the last 24 hours, as CSV, oldest first, in the device's time. " + WORDS +
                "logging false: the owner turned the log off (設定, スマホ連携, 明るさと近さを記録). " + ASKS,
            timeoutMs = 50_000L,
        ) {
            guard()
            log()
        },
    )

    suspend fun now(): JSONObject {
        gate.pass(MuseReads.LIGHT)
        val light = sensors.light() ?: throw CommandFailure("unavailable", "The device is not ready yet. Try again shortly.")
        return JSONObject().put("light_lux", light.lux ?: JSONObject.NULL).put("screen_percent", light.screen ?: JSONObject.NULL)
    }

    suspend fun log(): JSONObject = sensors.tell(gate, MuseReads.LIGHT, SensorLog.LIGHT)
}
