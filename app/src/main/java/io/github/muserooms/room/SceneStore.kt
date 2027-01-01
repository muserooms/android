package io.github.muserooms.room

import android.util.Log
import io.github.muserooms.base.CommandArgs
import io.github.muserooms.base.becomes
import io.github.muserooms.muse.protocol.CommandFailure
import java.io.File
import java.time.LocalTime

/** The room's files in [dir]: the scene of the day and of the night, and the clips in a folder beside them. */
internal class SceneStore(val dir: File) {
    val clipsDir = File(dir, "actions").also { it.mkdirs() }

    /** The scene for now: the night one at night when Muse made it, else the day one (or whichever exists). */
    fun background(night: Boolean = isNight()): RoomBackground {
        val day = scene(night = false)
        // A night version older than the day one belongs to the room before: Muse makes the day
        // scene first and the night one in a later round, so until then the new room shows at night too.
        val dark = scene(night = true)?.takeIf { day == null || it.lastModified() >= day.lastModified() }
        val file = (if (night) dark ?: day else day ?: dark) ?: return RoomBackground()
        val kind = kindOf(file.extension) ?: return RoomBackground()
        return RoomBackground(file, kind, file.lastModified())
    }

    fun scene(night: Boolean): File? = scenes(night).maxByOrNull { it.lastModified() }

    fun removeScene(night: Boolean) = scenes(night).forEach { it.delete() }

    /** Keeps [file] as the scene of the day or the [night]. The one before goes only when the new one is safe. */
    fun putScene(file: File, night: Boolean, ext: String): File {
        val place = File(dir, prefix(night) + ext)
        file.keptAs(place, "scene")
        scenes(night).filter { it != place }.forEach { it.delete() }
        return place
    }

    private fun prefix(night: Boolean) = if (night) "background-night." else "background."
    private fun scenes(night: Boolean): List<File> = dir.listFiles()?.filter { it.name.startsWith(prefix(night)) }.orEmpty()

    /** A saved clip by name, at night its night version, see [pickClip]. */
    fun clip(name: String): File? = pickClip(clips(), name, isNight())

    fun clipNames(): List<String> = saved().map { it.nameWithoutExtension }.sorted()

    fun putClip(file: File, name: String, ext: String) {
        val place = File(clipsDir, "$name.$ext")
        file.keptAs(place, "action")
        saved().filter { it.nameWithoutExtension == name && it != place }.forEach { it.delete() }
    }

    /** False when there was none. */
    fun removeClip(name: String): Boolean = saved().filter { it.nameWithoutExtension == name }.map { it.delete() }.any { it }

    private fun saved(): List<File> = clipsDir.listFiles()?.filterNot { it.name.startsWith(".") }.orEmpty()

    @Volatile private var clipCache: Pair<Long, List<File>>? = null

    /**
     * The saved clips, listed again only when the folder changes (its time moves on every save,
     * rename or delete): the screen asks on every render during a call.
     */
    private fun clips(): List<File> {
        val stamp = clipsDir.lastModified()
        clipCache?.let { (at, files) -> if (at == stamp && stamp != 0L) return files }
        return saved().also { clipCache = stamp to it }
    }

    /** Gives clips saved under an older state-loop name their name now. */
    fun renameOldClips() {
        val byName = saved().associateBy { it.nameWithoutExtension }
        renames(byName.keys.toList()).forEach { (from, to) ->
            val f = byName[from] ?: return@forEach
            if (f.renameTo(File(clipsDir, "$to.${f.extension}"))) Log.i("MuseRoomsRoom", "clip $from renamed $to")
        }
    }

    private fun File.keptAs(place: File, what: String) {
        if (!becomes(place)) { delete(); throw CommandFailure("failed", "Could not save the $what") }
    }

    companion object {
        val VIDEO_EXT = setOf("mp4", "m4v", "webm", "3gp")

        fun kindOf(ext: String): SceneKind? = when (ext.lowercase()) {
            in VIDEO_EXT -> SceneKind.VIDEO
            in CommandArgs.IMAGE_EXT -> SceneKind.IMAGE
            else -> null
        }

        /** Night runs from 18:00 to 6:00; Muse's night versions show then. */
        fun isNight(now: LocalTime = LocalTime.now()): Boolean = now.hour >= 18 || now.hour < 6

        /**
         * The state loops' names now, each with the names they had before. Clips saved under an older
         * name are renamed on the device ([renameOldClips]), so Muse need not upload them again.
         */
        private val STATE_LOOPS = mapOf(
            "connect" to listOf("connecting", "waking"),
            "listen" to listOf("listening"),
            "think" to listOf("thinking", "working"),
            "speak" to listOf("speaking"),
            "sleep" to listOf("sleeping"),
        )

        /** Saved clips under an older name, each with the name it should have now (with -night kept). */
        fun renames(names: List<String>): Map<String, String> {
            val old = STATE_LOOPS.flatMap { (now, before) -> before.map { it to now } }.toMap()
            return names.mapNotNull { n ->
                val night = n.endsWith("-night")
                val base = n.removeSuffix("-night")
                old[base]?.let { n to (if (night) "$it-night" else it) }
            }.filter { (_, to) -> to !in names }.distinctBy { it.second }.toMap()
        }

        /** The clip saved as [name], or at [night] its name-night version when there is one. */
        fun pickClip(files: List<File>, name: String, night: Boolean): File? {
            if (night) files.firstOrNull { it.nameWithoutExtension == "$name-night" }?.let { return it }
            return files.firstOrNull { it.nameWithoutExtension == name }
        }
    }
}
