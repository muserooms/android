package io.github.muserooms.update

import android.content.Context
import io.github.muserooms.BuildConfig
import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.JsonType
import io.github.muserooms.muse.protocol.Parameter
import org.json.JSONObject

/** Muse's commands for the app's own version: whether there is a newer one, installing it, and what each one changed. */
internal object UpdateCommands {
    /** [takesCalls]: the device is set up to take calls. [updateApp] updates the app when nothing is in the way. */
    fun commands(guard: () -> Unit, context: () -> Context?, takesCalls: () -> Boolean, updater: AppUpdater, updateApp: () -> Unit): List<Command> = listOf(
        Command(
            name = "muserooms.update",
            description = "The MuseRooms app version, whether a newer one is out on GitHub, and the automatic update time. With install=true, updates now: it installs after this call ends, then the app restarts. Install only when the owner asks. What each version changed is in muserooms.history. GitHub is asked at most once a minute; asked again sooner, this gives the last answer.",
            optional = mapOf("install" to Parameter(JsonType.BOOLEAN, "true to update now (the owner asked).")),
            timeoutMs = 60_000L,
        ) { params ->
            guard()
            val found = updater.check()
            val result = JSONObject()
                .put("current", BuildConfig.VERSION_NAME).put("current_date", BuildConfig.BUILD_DATE)
                .put("available", found?.version ?: JSONObject.NULL).put("available_date", found?.date ?: JSONObject.NULL)
                .put("automatic", if (updater.autoOn.value) "daily at %d:00".format(updater.autoHour.value) else "off")
            if (params.optBoolean("install", false)) {
                if (found == null) return@Command result.put("installing", false).put("note", "already the latest version")
                if (!updater.canUpdate()) throw CommandFailure("unavailable", "This build cannot update itself (only the release APK installed as the device owner can)")
                updateApp()
                result.put("installing", true).put("note", "installs when this call ends; the app then restarts")
            }
            result
        },
        Command(
            name = "muserooms.history",
            description = "What each version of MuseRooms changed, newest first: version, date and changes, each with what it is for the owner and the commands you do it with. current is the version on this Echo Show. next_version (次のバージョン) is what this Echo Show has beyond current, not released yet; its in_development works here too, but is still being made and tested. Include both when the owner asks what is new or what is being made. Use it for 何が新しくなった？, 開発中の機能は？, いつからできるの？ or 前のバージョンと何が違う？, and to know which features are there. Tell the owner only the few that matter, in your own words, without command names.",
            optional = mapOf(
                "version" to Parameter(JsonType.STRING, "Only this version, e.g. 0.3.0, or next for next_version."),
                "since" to Parameter(JsonType.STRING, "Only the versions after this one, e.g. the one you knew before."),
            ),
        ) { params ->
            guard()
            val ctx = context() ?: throw CommandFailure("unavailable", "The device is not ready yet. Try again shortly.")
            WhatsNew.json(WhatsNew.read(ctx), BuildConfig.VERSION_NAME, params.optString("version").trim(), params.optString("since").trim(), takesCalls = takesCalls())
        },
    )
}
