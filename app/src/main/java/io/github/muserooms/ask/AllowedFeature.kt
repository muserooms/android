package io.github.muserooms.ask

import android.content.Context
import io.github.muserooms.base.Feature
import io.github.muserooms.base.FeatureScope
import io.github.muserooms.muse.protocol.Command

/** What the owner allowed Muse to read from now on. It has no command: the others ask it. */
internal class AllowedFeature(private val gate: () -> MuseReadGate) : Feature {
    override fun load(context: Context) = gate().load(context.getSharedPreferences(MuseReadGate.PREFS, Context.MODE_PRIVATE))
    override fun commands(scope: FeatureScope) = emptyList<Command>()
    override suspend fun forgetOwner(context: Context) = gate().forgetOwner()
}
