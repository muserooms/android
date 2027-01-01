package io.github.muserooms.wake

import android.content.Context
import io.github.muserooms.base.Feature
import io.github.muserooms.base.FeatureScope
import io.github.muserooms.base.forgetEach
import io.github.muserooms.files.VmFiles
import io.github.muserooms.muse.protocol.CommandFailure
import java.io.File

/** [deleteOwn]: the device wakes to "Hey Muse" again, and the owner's own word is gone. */
internal class WakeWordFeature(private val room: () -> WakeWordSetup.Room, private val deleteOwn: () -> Unit) : Feature {
    override val topic = "wakeword"
    override fun guide() = WakeWordCommands.GUIDE
    override fun commands(scope: FeatureScope) = WakeWordCommands.commands(scope.checkPaired, scope.context, room()) { path ->
        val dir = scope.context()?.cacheDir ?: throw CommandFailure("unavailable", "The device is not ready yet. Try again shortly.")
        VmFiles.fetch(VmFiles.on(scope.session), path, WakeWords.MOST_BYTES, dir)
    }
    override fun ownerFiles(filesDir: File) = listOf(VoiceRecorder.FOLDER, WakeWords.FILE).map { File(filesDir, it) }
    override suspend fun forgetOwner(context: Context) = forgetEach(
        { VoiceRecorder.enrollment.end() }, { WakeWordSetup.forget(context) }, { deleteOwn() },
    )
}
