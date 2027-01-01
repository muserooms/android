package io.github.muserooms.command

import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import androidx.annotation.StringRes
import io.github.muserooms.R
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.base.QuickStep
import io.github.muserooms.muse.protocol.CommandFailure
import org.json.JSONObject

/** The music, the volume and the brightness in quick actions. */
internal class DeviceSteps(private val volume: CallVolume) {
    val all: List<QuickStep> = listOf(
        plain("media.play", R.string.quick_step_play),
        plain("media.pause", R.string.quick_step_pause),
        plain("media.next", R.string.quick_step_next),
        plain("media.previous", R.string.quick_step_previous),
        plain("media.restart", R.string.quick_step_restart),
        plain("media.show_queue", R.string.quick_say_queue),
        QuickStep("media.play_item", inPhrases = false),
        percent("audio.set_volume", R.string.quick_step_volume),
        percent("display.set_brightness", R.string.quick_step_brightness),
        volume("audio.volume_up", R.string.quick_step_volume_up, up = true),
        volume("audio.volume_down", R.string.quick_step_volume_down, up = false),
        brightness("display.brightness_up", R.string.quick_step_brighter, up = true),
        brightness("display.brightness_down", R.string.quick_step_darker, up = false),
    )

    private fun plain(command: String, @StringRes label: Int) = QuickStep(command, label = { res, _ -> res.getString(label) })

    private fun percent(command: String, @StringRes label: Int) = QuickStep(command,
        check = { if (it.optInt("percent", -1) !in 0..100) throw CommandFailure("invalid_params", "$command needs percent from 0 to 100") },
        label = { res, params -> res.getString(label, params.optInt("percent")) })

    private fun volume(command: String, @StringRes label: Int, up: Boolean) = QuickStep(command, label = { res, _ -> res.getString(label) }) { params ->
        context?.getSystemService(AudioManager::class.java)?.let { audio ->
            command("audio.set_volume", JSONObject().put("percent", nextVolume(volume.musicIndex(audio), CallVolume.top(audio), up, params.optBoolean("small"))))
        }
    }

    private fun brightness(command: String, @StringRes label: Int, up: Boolean) = QuickStep(command, label = { res, _ -> res.getString(label) }) { params ->
        context?.let { ctx: Context ->
            val level = Settings.System.getInt(ctx.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
            command("display.set_brightness", JSONObject().put("percent", nextBrightness(level, up, params.optBoolean("small"))))
        }
    }

    companion object {
        /** In percent, from [index] of [max]: about a fifth of the range, a tenth for "a little"; at least one step. */
        fun nextVolume(index: Int, max: Int, up: Boolean, little: Boolean): Int {
            val by = maxOf(1, max / if (little) 10 else 5)
            val next = (if (up) index + by else index - by).coerceIn(0, max)
            return (next * 100 + max / 2) / max
        }

        /** In percent, from the system's [level] of 255. It never goes dark. */
        fun nextBrightness(level: Int, up: Boolean, little: Boolean): Int {
            val by = if (little) 10 else 25
            return (level * 100 / 255 + if (up) by else -by).coerceIn(1, 100)
        }
    }
}
