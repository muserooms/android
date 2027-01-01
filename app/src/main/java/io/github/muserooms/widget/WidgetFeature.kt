package io.github.muserooms.widget

import android.content.Context
import io.github.muserooms.base.Feature
import io.github.muserooms.base.FeatureScope
import io.github.muserooms.base.forgetEach
import io.github.muserooms.files.VmFiles
import io.github.muserooms.music.MusicPlayer
import java.io.File

/** [music] has the player a widget command can show; [ran]: Muse ran the command of this name. */
internal class WidgetFeature(private val music: () -> MusicPlayer, private val ran: (String) -> Unit) : Feature {
    override val topic = "widgets"
    override fun guide() = WidgetGuide.text()
    override fun load(context: Context) = WidgetControls.load(context)
    override fun commands(scope: FeatureScope) =
        WidgetControls.commands(VmFiles.on(scope.session), music(), ran = ran, guard = scope.checkPaired)
    override val quickSteps get() = WidgetControls.quickSteps(music)
    override fun ownerFiles(filesDir: File) = listOf(File(filesDir, WidgetControls.FOLDER))
    override suspend fun forgetOwner(context: Context) = forgetEach({ WidgetControls.load(context) }, { WidgetControls.hideShown() })
}
