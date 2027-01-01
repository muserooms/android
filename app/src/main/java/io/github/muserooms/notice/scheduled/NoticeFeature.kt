package io.github.muserooms.notice.scheduled

import android.content.Context
import io.github.muserooms.base.Feature
import io.github.muserooms.base.FeatureScope
import java.io.File

internal class NoticeFeature(private val notices: () -> NoticeControls) : Feature {
    override val topic = "notices"
    override fun guide() = NoticeGuide.GUIDE
    override fun load(context: Context) = notices().load(context)
    override fun commands(scope: FeatureScope) = NoticeCommands(notices(), guard = scope.checkPaired).all()
    override fun ownerFiles(filesDir: File) = listOf(File(filesDir, NoticeControls.FILE))
    override suspend fun forgetOwner(context: Context) = load(context)
}
