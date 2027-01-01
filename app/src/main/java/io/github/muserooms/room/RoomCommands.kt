package io.github.muserooms.room

import io.github.muserooms.base.CommandArgs
import io.github.muserooms.files.ClipCheck
import io.github.muserooms.files.Media
import io.github.muserooms.files.VmFiles
import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.JsonType
import io.github.muserooms.muse.protocol.Parameter
import io.github.muserooms.screen.ScreenGeometry
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Muse's commands for its room. [guard] throws once the pairing a command came with is gone. */
internal class RoomCommands(
    private val room: RoomControls, private val vm: VmFiles.Vm, private val geo: ScreenGeometry, private val media: Media,
    private val guard: () -> Unit,
) {
    fun all(): List<Command> = listOf(
        Command(
            name = "display.set_scene",
            description = "Replace the background of your room, which stays on the Echo Show standby screen from then on. Only for when the owner wants a new room or background, not to show or enlarge a picture (画像を拡大して, 全画面で見せて): that is picture.full. " +
                "Takes a scene you made on this VM: a seamless looping video, or a still picture (${RoomGuide.panel(geo)}; scenes are ${geo.sceneW}x${geo.sceneH} panoramas that pan).",
            required = mapOf(
                "path" to Parameter(JsonType.STRING,
                    "Path on this VM, e.g. workspace/room.mp4. H.264 MP4 up to 24 MiB, or PNG/JPEG/WebP up to 8 MiB."),
            ),
            optional = mapOf(
                "time" to Parameter(JsonType.STRING, "day (default) or night: the night version shows from 18:00 to 6:00."),
            ),
            timeoutMs = 180_000L,
        ) { params ->
            guard()
            val time = params.optString("time", "day").trim().lowercase().ifEmpty { "day" }
            if (time != "day" && time != "night") throw CommandFailure("invalid_params", "time is day or night")
            setScene(params.optString("path", ""), night = time == "night")
        },
        Command(
            name = "display.clear_scene",
            description = "Remove your scene from the Echo Show standby screen. time night removes only the night version (the day one then shows at night too), day only the day one; all (default) removes both and shows your official avatar in its round frame again. Night clips (name-night) go with scene.remove_action.",
            optional = mapOf("time" to Parameter(JsonType.STRING, "all (default), day or night.")),
        ) { params ->
            guard()
            val time = params.optString("time", "all").trim().lowercase().ifEmpty { "all" }
            if (time !in setOf("all", "day", "night")) throw CommandFailure("invalid_params", "time is all, day or night")
            room.changeScene {
                if (time != "night") it.removeScene(night = false)
                if (time != "day") it.removeScene(night = true)
            }
            JSONObject().put("removed", time).put("scene", if (room.background.value.file == null) "avatar" else "kept")
        },
        Command(
            name = "scene.add_action",
            description = "Save a short one-shot video you made on this VM (for example you jumping or waving, same camera as your scene loop) " +
                "as a named action that scene.action can play on the Echo Show.",
            required = mapOf(
                "name" to Parameter(JsonType.STRING, "Action name: lowercase letters, digits, - or _, up to 32 characters."),
                "path" to Parameter(JsonType.STRING, "H.264 MP4 on this VM, up to 24 MiB."),
            ),
            timeoutMs = 180_000L,
        ) { params ->
            guard()
            addAction(params.optString("name", ""), params.optString("path", ""))
        },
        Command(
            name = "scene.action",
            description = "Play a saved one-shot action clip once; the main loop then comes back by itself. It never loops and needs no stop; " +
                "the result says how long it runs. Not for the state loops (listen, think, speak...), which follow the call. ",
            required = mapOf("name" to Parameter(JsonType.STRING, "Action name.")),
        ) { params ->
            guard()
            val name = CommandArgs.name(params.optString("name", ""))
            val saved = room.store()
            // At night a saved name-night clip plays instead, as on the home screen.
            val file = saved.clip(name)
                ?: throw CommandFailure("not_found", "No action named $name. Saved: ${saved.clipNames().joinToString().ifEmpty { "none" }}")
            room.play(name, file)
            val ms = media.lengthMs(file)
            JSONObject().put("playing", name).put("plays", "once").apply { if (ms > 0) put("seconds", Math.round(ms / 100.0) / 10.0) }
        },
        Command(
            name = "scene.brief",
            description = "Get the full brief for making your home scene for the Echo Show screen. Read it before building or changing a scene.",
        ) {
            guard()
            JSONObject().put("brief", RoomGuide.brief(geo))
        },
        Command(
            name = "scene.list",
            description = "Report the current Echo Show scene kind and the saved action names.",
        ) {
            guard()
            val bg = room.background.value
            val saved = room.store()
            JSONObject().put("scene", if (bg.file == null) "avatar" else bg.kind.name.lowercase())
                .put("day", saved.scene(night = false) != null).put("night", saved.scene(night = true) != null).put("now", if (SceneStore.isNight()) "night" else "day")
                .put("actions", JSONArray(saved.clipNames()))
        },
        Command(
            name = "scene.remove_action",
            description = "Delete a saved action clip from the Echo Show.",
            required = mapOf("name" to Parameter(JsonType.STRING, "Action name.")),
        ) { params ->
            guard()
            val name = CommandArgs.name(params.optString("name", ""))
            JSONObject().put("removed", room.store().removeClip(name))
        },
    )

    /** The size of what arrived in [file], once it is known to fit the screen and to move; else it is deleted, and Muse told why. */
    private fun checked(file: File, kind: SceneKind): JSONObject = try {
        val clip = if (kind == SceneKind.VIDEO) media.clip(file) else null
        val (w, h) = if (clip != null) ClipCheck.size(clip) else media.picture(file)
        val geo = ScreenGeometry.current
        if (!geo.sceneShapeOk(w, h)) throw CommandFailure("wrong_size", RoomGuide.wrongSize(w, h, geo))
        clip?.let(ClipCheck::plays)
        clip?.let(ClipCheck::moves)
        JSONObject().put("width", w).put("height", h)
    } catch (e: CommandFailure) {
        file.delete()
        throw e
    }

    private suspend fun addAction(rawName: String, raw: String): JSONObject {
        // A state loop under an older name is saved under its name now.
        val name = CommandArgs.name(rawName).let { SceneStore.renames(listOf(it))[it] ?: it }
        val path = VmFiles.checkPath(raw)
        val ext = path.substringAfterLast('.', "").lowercase()
        if (ext !in SceneStore.VIDEO_EXT) throw CommandFailure("unsupported", "Actions are MP4 videos")
        val store = room.store()
        val existing = store.clipNames()
        if (name !in existing && existing.size >= MAX_ACTIONS) throw CommandFailure("full", "Up to $MAX_ACTIONS actions; remove one first")
        return receive(path, SceneKind.VIDEO, store.clipsDir, ext) { file -> store.putClip(file, name, ext) }.put("saved", name)
    }

    private suspend fun setScene(raw: String, night: Boolean): JSONObject {
        val path = VmFiles.checkPath(raw)
        val ext = path.substringAfterLast('.', "").lowercase()
        val kind = SceneStore.kindOf(ext) ?: throw CommandFailure("unsupported", "Use an MP4 video (or a PNG, JPEG or WebP picture); HTML scenes are not used")
        val store = room.store()
        var kept: File? = null
        val info = receive(path, kind, store.dir, ext) { file -> room.changeScene { kept = it.putScene(file, night, ext) } }
        return info.put("saved", if (night) "night" else "day").put("shown_now", room.background.value.file == kept).put("kind", kind.name.lowercase())
            .put("screen", RoomGuide.screenNote(ScreenGeometry.current))
    }

    /** Fetches the file at [path] into [dir], checks it and has [keep] put it in its place; its sizes. */
    private suspend fun receive(path: String, kind: SceneKind, dir: File, ext: String, keep: (File) -> Unit): JSONObject = VmFiles.alone {
        val got = VmFiles.receive(vm, path, if (kind == SceneKind.VIDEO) MAX_VIDEO else MAX_IMAGE, dir, ext)
        withContext(Dispatchers.IO) {
            try { guard() } catch (e: Throwable) { got.file.delete(); throw e }
            checked(got.file, kind).put("bytes", got.size).also { keep(got.file) }
        }
    }

    private companion object {
        const val MAX_IMAGE = 8 * 1024 * 1024
        const val MAX_VIDEO = 24 * 1024 * 1024
        const val MAX_ACTIONS = 16
    }
}
