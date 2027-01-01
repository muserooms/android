package io.github.muserooms.talk.quick

import android.content.Context
import io.github.muserooms.base.Feature
import io.github.muserooms.base.FeatureScope
import io.github.muserooms.base.QuickStep
import java.io.File

/** [steps]: what every feature offers for them. */
internal class QuickActionFeature(private val actions: () -> QuickActions, private val steps: () -> List<QuickStep>) : Feature {
    override fun load(context: Context) = actions().load(context, steps())
    override fun commands(scope: FeatureScope) = QuickCommands(actions(), scope.checkPaired).all()
    override fun ownerFiles(filesDir: File) = listOf(File(filesDir, QuickActions.FILE))
    override suspend fun forgetOwner(context: Context) = actions().forget()
}
