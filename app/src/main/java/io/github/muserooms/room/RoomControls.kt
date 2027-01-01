package io.github.muserooms.room

import android.content.Context
import io.github.muserooms.files.DeviceMedia
import io.github.muserooms.files.Media
import io.github.muserooms.files.VmFiles
import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.screen.ScreenGeometry
import java.io.File
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

/** What Muse asked the scene to do; the screen plays it when it can. */
sealed class RoomCue {
    /** A saved action clip to play once. */
    data class Act(val name: String, val file: File) : RoomCue()
}

enum class SceneKind { IMAGE, VIDEO }

data class RoomBackground(val file: File? = null, val kind: SceneKind = SceneKind.IMAGE, val stamp: Long = 0L) {
    val video: Boolean get() = kind == SceneKind.VIDEO
}

/**
 * The standby scene, made entirely by Muse: a looping video (or a picture) saved on the Muse VM,
 * plus short action clips Muse made for it. No HTML or three.js scenes: the room is video.
 */
object RoomControls {
    const val FOLDER = "room"

    private val _background = MutableStateFlow(RoomBackground())
    val background: StateFlow<RoomBackground> = _background
    private val _cues = MutableSharedFlow<RoomCue>(extraBufferCapacity = 16)
    val cues: SharedFlow<RoomCue> = _cues
    private var store: SceneStore? = null

    fun load(ctx: Context) {
        store = SceneStore(File(ctx.filesDir, FOLDER)).also { it.renameOldClips() }
        changeScene {}
    }

    internal fun store(): SceneStore = store ?: throw CommandFailure("unavailable", "The device is not ready yet. Try again shortly.")

    /** Has [change] save or remove a scene, and shows what is there after it. */
    internal fun changeScene(change: (SceneStore) -> Unit) {
        val kept = store()
        change(kept)
        _background.value = kept.background()
    }

    /** Called now and then by the screen, so the scene turns to night and back on time. */
    fun refreshTime() {
        val next = store?.background() ?: return
        if (next.file != _background.value.file || next.stamp != _background.value.stamp) _background.value = next
    }

    /** A saved clip by name, e.g. the "listen" loop for the call state. */
    fun actionFile(name: String): File? = store?.clip(name)

    /** The screen plays [file] once, when it can. */
    internal fun play(name: String, file: File) { _cues.tryEmit(RoomCue.Act(name, file)) }

    /** Plays a saved action from an adb broadcast, for checking the screen without Muse. */
    fun playLocally(name: String): String {
        val file = actionFile(name.lowercase()) ?: return "ERROR: no action named $name"
        play(name.lowercase(), file)
        return "OK: playing $name"
    }

    internal fun commands(vm: VmFiles.Vm, geo: ScreenGeometry = ScreenGeometry.current, media: Media = DeviceMedia, guard: () -> Unit): List<Command> =
        RoomCommands(this, vm, geo, media, guard).all()
}
