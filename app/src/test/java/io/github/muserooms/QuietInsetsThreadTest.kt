package io.github.muserooms

import android.app.Activity
import android.os.Handler
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class QuietInsetsThreadTest {
    /** Robolectric cleans up after this; without the shadow it fails there, and so does each test after it. */
    @Test
    fun `a test ends well although the thread of the bars died`() {
        Robolectric.buildActivity(Activity::class.java).setup()
        val thread = QuietInsetsThread.now()!!
        thread.setUncaughtExceptionHandler { _, _ -> }
        Handler(thread.looper).post { error("the display is gone") }
        thread.join(5_000)
        assertFalse(thread.isAlive)
    }
}
