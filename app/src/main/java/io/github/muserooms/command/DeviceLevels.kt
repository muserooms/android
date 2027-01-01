package io.github.muserooms.command

import android.content.Context
import android.media.AudioManager
import android.provider.Settings
import io.github.muserooms.ask.CommandPermissions
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.muse.protocol.CommandFailure
import kotlin.math.roundToInt
import org.json.JSONObject

/** Sets the device's volume and brightness, in percent, and tells what came of it. */
internal object DeviceLevels {
    /** [silent]: the volume is at 0 now. */
    fun setVolume(ctx: Context, volume: CallVolume, percent: Int, silent: () -> Unit): JSONObject {
        val audio = ctx.getSystemService(AudioManager::class.java)
            ?: throw CommandFailure("unavailable", "The device's audio service is not ready. Try again shortly.")
        if (audio.isVolumeFixed) throw CommandFailure("unsupported", "volume is fixed")
        val max = CallVolume.top(audio)
        // During a call that has the music down, this is the level it comes back to.
        volume.setMusicIndex(levelForPercent(percent, max))
        val actual = volume.musicIndex(audio)
        if (actual == 0) silent()
        return JSONObject().put("percent", (actual * 100.0 / max).roundToInt()).put("level", actual).put("max_level", max)
    }

    fun setBrightness(ctx: Context, percent: Int): JSONObject {
        if (!Settings.System.canWrite(ctx)) throw CommandPermissions.missingAccess()
        val resolver = ctx.contentResolver
        val level = levelForPercent(percent, 255).coerceAtLeast(1)
        if (!Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, level) ||
            !Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
        ) throw CommandFailure("failed", "could not set manual brightness")
        return JSONObject().put("percent", percent).put("level", level)
    }
}

/** The device's own step nearest to [percent], with [max] for 100. */
internal fun levelForPercent(percent: Int, max: Int): Int = (percent * max / 100.0).roundToInt()
