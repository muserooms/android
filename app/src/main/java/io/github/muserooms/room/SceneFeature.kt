package io.github.muserooms.room

import android.content.Context
import io.github.muserooms.base.Feature
import io.github.muserooms.base.FeatureScope
import io.github.muserooms.files.VmFiles
import java.io.File

internal object SceneFeature : Feature {
    override val topic = "scene"
    override fun guide() = RoomGuide.GUIDE
    override fun load(context: Context) = RoomControls.load(context)
    override fun commands(scope: FeatureScope) = RoomControls.commands(VmFiles.on(scope.session), guard = scope.checkPaired)
    override fun ownerFiles(filesDir: File) = listOf(File(filesDir, RoomControls.FOLDER))
    // The store has wiped the files: loading again empties what is shown.
    override suspend fun forgetOwner(context: Context) = RoomControls.load(context)
}
