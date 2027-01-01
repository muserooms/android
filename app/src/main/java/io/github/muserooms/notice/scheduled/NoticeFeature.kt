package io.github.muserooms.notice.scheduled

import android.content.Context
import io.github.muserooms.base.Feature
import io.github.muserooms.base.FeatureScope
import java.io.File

internal object NoticeFeature : Feature {
    override val topic = "notices"
    override fun guide() = NoticeGuide.GUIDE
    override fun load(context: Context) = NoticeControls.load(context)
    override fun commands(scope: FeatureScope) = NoticeCommands(NoticeControls, guard = scope.checkPaired).all()
    override fun ownerFiles(filesDir: File) = listOf(File(filesDir, NoticeControls.FILE))
    override suspend fun forgetOwner(context: Context) = NoticeControls.load(context)
}
