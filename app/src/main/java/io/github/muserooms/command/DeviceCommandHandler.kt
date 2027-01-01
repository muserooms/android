package io.github.muserooms.command

import android.content.Context
import android.os.SystemClock
import io.github.muserooms.BuildConfig
import io.github.muserooms.ask.CommandPermissions
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.base.matchesPairing
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.music.MediaControls
import io.github.muserooms.music.MusicPlayer
import io.github.muserooms.music.PlayerFade
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.talk.quick.MusicOnce
import io.github.muserooms.talk.sanitizeDisplayText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONObject

/** Runs the commands of the device itself, for Muse, for the settings and for a quick action: music, volume, brightness, its state and the pinned note. */
internal class DeviceCommandHandler(
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    private val store: () -> GadgetStateStore?,
    private val appContext: () -> Context?,
    private val closeSoundPlayer: () -> Unit,
    private val musicOnce: MusicOnce,
    private val player: MusicPlayer,
    private val volume: CallVolume,
    private val savePinned: (ownerKey: String, text: String) -> Unit = { _, _ -> },
) {
    internal fun executeDeviceCommand(
        name: String,
        params: JSONObject,
        ownerKey: String? = null,
        /** A quick action the device runs itself: not Muse's copy of it, so never skipped as one. */
        quick: Boolean = false,
    ): JSONObject = when (name) {
        in MediaControls.descriptions -> music(name, params, ownerKey, quick)
        "audio.set_volume" -> level(params, ownerKey) { ctx, percent -> DeviceLevels.setVolume(ctx, volume, percent, closeSoundPlayer) }
        "display.set_brightness" -> level(params, ownerKey, DeviceLevels::setBrightness)
        "muserooms.health" -> health()
        "display.card" -> pin(sanitizeDisplayText(params.optString("text", "")).trim().take(200), ownerKey)
        else -> throw CommandFailure("unsupported", "unknown command: $name")
    }

    private fun paired(ownerKey: String?) {
        if (ownerKey == null || store()?.matchesPairing(ownerKey) != true) throw unpaired()
    }

    private fun unpaired() = CommandFailure("unpaired", "This Muse is not paired with the device")

    private fun ready(): Context = appContext() ?: throw CommandFailure("unavailable", "The device is not ready yet. Try again shortly.")

    private fun music(name: String, params: JSONObject, ownerKey: String?, quick: Boolean): JSONObject {
        paired(ownerKey)
        // The device already ran this for the user's own words ("Hey Muse, next song").
        if (!quick && !musicOnce.museMayRun(name)) return JSONObject().put("result", "already done on the device")
        // The phone's music over Bluetooth first; it needs no notification access.
        player.execute(name, params)?.let { return it }
        val ctx = ready()
        if (!MediaControls.hasAccess(ctx)) {
            if (name in MediaControls.queueCommands || name == "media.show_queue") {
                throw CommandFailure("no_active_media_session", "No phone is connected over Bluetooth and no player is active")
            }
            throw CommandPermissions.missingAccess()
        }
        return MediaControls.execute(ctx, PlayerFade(volume), name, params)
    }

    private fun level(params: JSONObject, ownerKey: String?, set: (Context, Int) -> JSONObject): JSONObject {
        val percent = (params.opt("percent") as? Number)?.toDouble()
        if (percent == null || percent !in 0.0..100.0 || percent % 1.0 != 0.0) {
            throw CommandFailure("invalid_params", "percent must be an integer from 0 to 100")
        }
        paired(ownerKey)
        return set(ready(), percent.toInt())
    }

    private fun health(): JSONObject {
        val rt = Runtime.getRuntime()
        val s = _state.value
        return JSONObject()
            .put("sdk_version", BuildConfig.MUSE_GADGET_SDK_VERSION)
            .put("uptime_seconds", SystemClock.elapsedRealtime() / 1000L)
            .put("jvm_used_mb", (rt.totalMemory() - rt.freeMemory()) / (1024 * 1024))
            .put("wake_listening_active", s.wakeListeningActive)
            .put("hardware_mic_muted", s.hardwareMicMuted)
    }

    /** Pins [text] on the home screen; an empty one takes the note away. */
    private fun pin(text: String, ownerKey: String?): JSONObject {
        val st = store()
        if (ownerKey != null && st != null && !st.matchesPairing(ownerKey)) throw unpaired()
        var accepted = true
        _state.update { prev ->
            accepted = ownerKey == null ||
                ((st == null || st.matchesPairing(ownerKey)) &&
                    (prev.pairedOwnerKey == ownerKey || (st == null && prev.pairedOwnerKey.isEmpty())))
            if (accepted) prev.copy(pinnedNotice = text) else prev
        }
        if (!accepted) throw unpaired()
        savePinned(_state.value.pairedOwnerKey, text)
        return JSONObject().put("pinned", text)
    }
}
