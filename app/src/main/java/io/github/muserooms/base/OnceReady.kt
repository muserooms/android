package io.github.muserooms.base

import android.content.Context

/** Something that needs the app's [context], made once it is there; everyone gets the same one. */
internal class OnceReady<T : Any>(private val context: () -> Context?, private val make: (Context) -> T) {
    @Volatile private var made: T? = null

    /** Null before the app is ready. */
    val value: T? get() = made ?: synchronized(this) { made ?: context()?.let(make)?.also { made = it } }
}
