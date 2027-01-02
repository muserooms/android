package io.github.muserooms.base

import android.content.Context
import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.muse.protocol.LinkSession
import java.io.File

/**
 * One thing the room can do for Muse, with all that belongs to it: what it loads, its commands, its guide and what it
 * forgets. It lives in the folder of what it is about, and what it needs of the running app it gets when it is made.
 * The list of all is in `command/Features.kt`.
 */
internal interface Feature {
    /** The topic of muserooms.guide that explains it, or null when the commands say enough. */
    val topic: String? get() = null
    fun guide(): String = ""
    /** Reads what the feature keeps on the device; when the app starts. */
    fun load(context: Context) = Unit
    fun commands(scope: FeatureScope): List<Command>
    /** Those of its commands that work in quick actions. */
    val quickSteps: List<QuickStep> get() = emptyList()
    /** What it keeps of the owner under [filesDir]: the store deletes it with the pairing, and it is deleted again right before [forgetOwner]. Settings of the device are not the owner's. */
    fun ownerFiles(filesDir: File): List<File> = emptyList()
    /** The owner is gone: deletes what was theirs. It has no default, so that nobody forgets it: say so when there is nothing. It is called again when it throws. */
    suspend fun forgetOwner(context: Context)
}

/** What the commands of one connection to Muse need from the app. */
internal class FeatureScope(
    val session: LinkSession,
    /** Throws unless the pairing the commands were registered for still holds. */
    val checkPaired: () -> Unit,
    val context: () -> Context?,
)
