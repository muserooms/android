package io.github.muserooms.ui.settings

import android.graphics.Bitmap
import android.widget.FrameLayout
import io.github.muserooms.base.HttpsFiles
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.notice.iphone.PhoneNotice
import io.github.muserooms.notice.iphone.iPhoneNoticeId
import io.github.muserooms.notice.iphone.toNotice
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.common.MuseCards
import io.github.muserooms.ui.looksLike
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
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
        screen.dialog!!.looksLike("notices-none")
        screen.tap("通知を表示する")
        assertFalse(PhoneNotices.enabled.value)
    }

    @Test
    fun `each app that sent a notice has a switch of its own`() {
        val network = HttpsFiles.connect
        // The app's icon is looked for on the network.
        HttpsFiles.connect = { throw IOException("no network") }
        try {
            PhoneNotices.initialize(screen.activity) { null }
            for ((i, app) in listOf("Chat", "News").withIndex()) PhoneNotices.add(PhoneNotice(i + 1, "com.example.$app", app, "Hanako", "Hello", "Hello").toNotice())
            PhoneNoticesCard(screen.activity, MuseCards(screen.activity, screen.geo.scale) {}, scope, badges).show()
            screen.settle()
            assertTrue(screen.texts().toString(), screen.texts().containsAll(listOf("Chat", "News")))
            screen.dialog!!.looksLike("notices-apps")
            screen.tap("News")
            assertEquals(mapOf("Chat" to true, "News" to false), PhoneNotices.apps.value.associate { it.name to it.on })
        } finally {
            HttpsFiles.connect = network
            runBlocking { PhoneNotices.forgetOwner() }
            for (uid in 1..2) PhoneNotices.remove(iPhoneNoticeId(uid))
        }
        assertTrue("the next owner starts anew", PhoneNotices.apps.value.isEmpty())
    }
}
