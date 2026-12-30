package io.github.muserooms.ui.room

import java.io.File

/** A clip to play: over the whole panel or in the round frame, in a loop or once. */
internal data class Clip(val file: File, val inFrame: Boolean, val loops: Boolean)

/** Which parts of the room are on screen. */
internal data class Layers(
    val emptyRoom: Boolean,
    val frame: Boolean,
    /** The ring that waits for the avatar. */
    val waiting: Boolean,
    val picture: Boolean,
    val video: Boolean,
)

/**
 * What the room shows and which clip plays: a one-shot action first, then the loop of the call
 * state, then the scene's own loop; without a scene, the avatar's clip in the round frame.
 */
internal class SceneClips {
    /** Off while the room is out of sight: nothing plays. */
    var active = false
        private set
    var inCall = false
    /** The avatar is being fetched; the round frame shows the waiting ring until it comes. */
    var loading = false

    /** The scene Muse made, or null for the empty room. */
    var scene: File? = null
        private set
    var sceneIsVideo = false
        private set
    private var sceneStamp = 0L
    /** A one-shot clip that plays now. */
    private var action: File? = null
    /** A loop Muse made for the current call state (listening, thinking, speaking). */
    private var stateLoop: File? = null
    private var avatarClip: File? = null
    /** Whether there is an avatar (still or clip) to put in the round frame. */
    private var hasAvatar = false

    /** Changes whenever the room behind changes (another scene, a remade one, or the empty room). */
    val sceneKey: Long get() = scene?.let { it.path.hashCode().toLong() * 31 + sceneStamp } ?: -1L

    /** True while the waiting ring is up (no avatar yet, one on its way). */
    val waiting: Boolean get() = loading && !hasAvatar && !inCall

    /** False when [file], last changed at [stamp], is the scene already. A new scene ends every clip of the last one. */
    fun setScene(file: File?, isVideo: Boolean, stamp: Long): Boolean {
        if (isScene(file, stamp) && isVideo == sceneIsVideo) return false
        scene = file
        stateLoop = null
        sceneIsVideo = isVideo
        sceneStamp = stamp
        action = null
        return true
    }

    /** Whether the scene is still [file] as it was at [stamp]. */
    fun isScene(file: File?, stamp: Long): Boolean = scene == file && sceneStamp == stamp

    /** The loop to play instead of the scene's own, or null for that one. True when it is due at once. */
    fun setStateLoop(file: File?): Boolean {
        if (file == stateLoop) return false
        if (scene == null) {
            stateLoop = null
            return false
        }
        stateLoop = file
        // While a one-shot action plays, the new loop starts when it ends.
        return action == null
    }

    /** False when nothing changed in what the frame shows. */
    fun setAvatar(hasStill: Boolean, clip: File?): Boolean {
        val has = hasStill || clip != null
        if (clip == avatarClip && has == hasAvatar) return false
        avatarClip = clip
        hasAvatar = has
        return true
    }

    /** False when it was so already. */
    fun setActive(on: Boolean): Boolean {
        if (active == on) return false
        active = on
        if (!on) action = null
        return true
    }

    /** Plays [file] once. False when there is no room on screen to play it in. */
    fun act(file: File): Boolean {
        if (!active || scene == null) return false
        action = file
        return true
    }

    /** The one-shot clip has ended or failed: it does not come again. True when one was playing. */
    fun actionOver(): Boolean = (action != null).also { action = null }

    /** The clip that should play while the room is in sight, or null for none. */
    fun due(): Clip? {
        action?.let { return Clip(it, inFrame = false, loops = false) }
        if (scene == null) return avatarClip?.let { Clip(it, inFrame = true, loops = true) }
        return (stateLoop ?: scene?.takeIf { sceneIsVideo })?.let { Clip(it, inFrame = false, loops = true) }
    }

    fun layers(): Layers {
        val sceneShown = scene != null
        val clip = action != null || stateLoop != null
        return Layers(
            emptyRoom = !sceneShown,
            // No empty white disc: the frame is there for an avatar, or for the ring while one comes.
            frame = !sceneShown && (hasAvatar || waiting),
            waiting = waiting,
            picture = sceneShown && !sceneIsVideo && !clip,
            video = sceneShown && (sceneIsVideo || clip),
        )
    }
}
