package io.github.muserooms.ui.settings

import android.graphics.Bitmap
import android.widget.FrameLayout
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.ui.OnScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PhoneNoticesCardTest {
    private val screen = OnScreen()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val badges = object : AppBadges {
        override fun badge(app: String, name: String, icon: Bitmap?, letterSize: Int, radius: Float) = FrameLayout(screen.activity)
        override fun fill(badge: FrameLayout, icon: Bitmap) = Unit
    }

    @After
    fun done() { PhoneNotices.setEnabled(true); scope.cancel() }

    @Test
    fun `the notices can be turned off, and without any it tells what to do on the iPhone`() {
        PhoneNoticesCard(screen.activity, MuseCards(screen.activity, screen.geo.scale) {}, scope, badges).show()
        screen.settle()
        assertTrue(PhoneNotices.apps.value.isEmpty())
        assertEquals(1, screen.texts().count { "システム通知を共有" in it })
        screen.tap("通知を表示する")
        assertFalse(PhoneNotices.enabled.value)
    }
}
