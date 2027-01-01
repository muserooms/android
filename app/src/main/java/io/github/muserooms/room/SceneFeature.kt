package io.github.muserooms.room

import android.content.Context
import io.github.muserooms.base.Feature
import io.github.muserooms.base.FeatureScope
import io.github.muserooms.files.VmFiles
import java.io.File

internal class SceneFeature(private val scene: () -> RoomControls) : Feature {
    override val topic = "scene"
    override fun guide() = RoomGuide.GUIDE
    override fun load(context: Context) = scene().load(context)
    override fun commands(scope: FeatureScope) = scene().commands(VmFiles.on(scope.session), guard = scope.checkPaired)
    override fun ownerFiles(filesDir: File) = listOf(File(filesDir, RoomControls.FOLDER))
    // The store has wiped the files: loading again empties what is shown.
    override suspend fun forgetOwner(context: Context) = scene().load(context)
}
