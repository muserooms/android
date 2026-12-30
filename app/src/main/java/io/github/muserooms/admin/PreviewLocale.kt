package io.github.muserooms.admin

import android.content.Context
import android.content.res.Configuration
import io.github.muserooms.BuildConfig
import java.util.Locale

/**
 * Debug builds only: shows the app in another language than the device's, for screenshots
 * (ACTION_PREVIEW_LOCALE). Release builds always follow the device.
 */
object PreviewLocale {
    private const val PREFS = "preview"
    private const val KEY = "locale"

    fun set(ctx: Context, tag: String?) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().apply {
            if (tag.isNullOrBlank()) remove(KEY) else putString(KEY, tag)
        }.commit()
    }

    private fun locale(ctx: Context): Locale? {
        if (!BuildConfig.DEBUG) return null
        val tag = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: return null
        return Locale.forLanguageTag(tag)
    }

    /** [base] in the preview language, or [base] itself when none is set. */
    fun wrap(base: Context): Context {
        val l = locale(base) ?: return base
        Locale.setDefault(l)
        val conf = Configuration(base.resources.configuration).apply { setLocale(l) }
        @Suppress("DEPRECATION")
        base.applicationContext?.resources?.updateConfiguration(conf, base.resources.displayMetrics)
        return base.createConfigurationContext(conf)
    }
}
