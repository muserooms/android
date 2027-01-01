package io.github.muserooms.widget

import android.content.Context
import io.github.muserooms.base.Feature
import io.github.muserooms.base.FeatureScope
import io.github.muserooms.base.forgetEach
import io.github.muserooms.files.VmFiles
import java.io.File

/** [ran]: Muse ran the command of this name. */
internal class WidgetFeature(private val widgets: () -> WidgetControls, private val ran: (String) -> Unit) : Feature {
    override val topic = "widgets"
    override fun guide() = WidgetGuide.text()
    override fun load(context: Context) = widgets().load(folder(context.filesDir))
    override fun commands(scope: FeatureScope) =
        widgets().commands(VmFiles.on(scope.session), ran = ran, guard = scope.checkPaired)
    override val quickSteps get() = widgets().quickSteps
    override fun ownerFiles(filesDir: File) = listOf(folder(filesDir))
    override suspend fun forgetOwner(context: Context) = forgetEach({ load(context) }, { widgets().hideShown() })

    private fun folder(filesDir: File) = File(filesDir, WidgetControls.FOLDER)
}
