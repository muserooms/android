package io.github.muserooms.ui.rest

import android.view.View
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.looksLike
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SuspendedScreenTest {
    private val screen = OnScreen()
    private val rest = SuspendedScreen(screen.activity, screen.geo).also { it.view.visibility = View.VISIBLE; screen.show(it.view) }
    private val title = "Museは休止中です"

    @Test
    fun `without a sleeping clip the words tell that Muse rests`() {
        assertEquals(1, screen.texts().count { it == title })
        assertTrue(screen.cutOff().isEmpty())
        rest.view.looksLike("suspended")
        rest.view.performClick()
        screen.settle()
        assertEquals("a tap adds nothing", 1, screen.texts().count { it == title })
    }

    @Test
    fun `over the clip they come with a tap and leave by themselves`() {
        rest.setSleepClip(true)
        assertTrue(screen.texts().toString(), screen.texts().isEmpty())
        rest.view.performClick()
        screen.pass(600)
        assertTrue(title in screen.texts())
        screen.pass(6_000)
        assertTrue(screen.texts().isEmpty())
        rest.setSleepClip(false)
        assertTrue(title in screen.texts())
    }
}
