package io.github.muserooms.base

import android.content.Context
import java.util.Locale

internal object AppStrings {
    fun get(context: Context?, resId: Int, fallback: String): String =
        context?.getString(resId)?.takeIf { it.isNotEmpty() } ?: fallback

    fun format(context: Context?, resId: Int, fallback: String, vararg args: Any): String =
        context?.getString(resId, *args)?.takeIf { it.isNotEmpty() }
            ?: String.format(Locale.US, fallback, *args)
}

/** The app's texts in the language of [context], for the classes that do not have one of their own. */
internal class AppTexts(private val context: () -> Context?) {
    fun get(resId: Int, fallback: String): String = AppStrings.get(context(), resId, fallback)

    fun format(resId: Int, fallback: String, vararg args: Any): String =
        AppStrings.format(context(), resId, fallback, *args)
}
