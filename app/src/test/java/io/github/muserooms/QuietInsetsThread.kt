package io.github.muserooms

import android.os.HandlerThread
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

/**
 * Android moves its bars on a thread of its own, from the start of every activity. A test that ends meanwhile takes the
 * display away from it, and the thread dies. Robolectric cannot clean up after a dead one, and then every later test fails
 * as well. This cleans up either way (`robolectric.properties`).
 */
@Implements(className = "android.view.InsetsAnimationThread", isInAndroidSdk = false)
internal class QuietInsetsThread {
    companion object {
        private val fields = listOf("sInstance", "sHandler").map { Class.forName(NAME).getDeclaredField(it).apply { isAccessible = true } }
        const val NAME = "android.view.InsetsAnimationThread"

        /** The thread that runs now, or null. */
        fun now() = fields[0].get(null) as HandlerThread?

        @JvmStatic
        @Implementation
        @Suppress("unused")
        fun release() {
            // Null for a dead one.
            now()?.looper?.quitSafely()
            fields.forEach { it.set(null, null) }
        }
    }
}
