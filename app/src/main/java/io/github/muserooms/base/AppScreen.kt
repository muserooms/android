package io.github.muserooms.base

import android.content.ComponentName
import android.content.Context
import android.content.Intent

/** The app's one screen, for the parts below it: they only bring it up, and need not know its class. */
internal object AppScreen {
    /** `ui.MainActivity`; a test holds the two together. */
    const val CLASS = "io.github.muserooms.ui.MainActivity"

    fun component(ctx: Context) = ComponentName(ctx, CLASS)

    /** From outside an activity. */
    fun intent(ctx: Context): Intent = Intent().setComponent(component(ctx)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}
