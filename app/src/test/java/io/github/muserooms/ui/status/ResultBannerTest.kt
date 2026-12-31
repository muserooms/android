package io.github.muserooms.ui.status

import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.looksLike
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** What came of a command, in words at the bottom. */
@RunWith(RobolectricTestRunner::class)
class ResultBannerTest {
    private val screen = OnScreen()
    private val banner = ResultBanner(screen.activity, screen.geo).also { screen.show(it.layer) }

    @Test
    fun `it goes after five seconds`() {
        banner.show("保存しました")
        screen.pass(4_900)
        assertEquals(listOf("保存しました"), screen.texts())
        screen.pass(200)
        assertEquals(emptyList<String>(), screen.texts())
    }

    /** By itself: time can pass while a picture is taken. */
    @Test
    fun `it is a pill at the bottom`() {
        banner.show("保存しました")
        screen.settle()
        banner.layer.looksLike("banner")
    }

    @Test
    fun `the next one takes its place and has its own time`() {
        banner.show("保存しました")
        screen.pass(3_000)
        banner.show("削除しました")
        screen.pass(3_000)
        assertEquals(listOf("削除しました"), screen.texts())
        screen.pass(3_000)
        assertEquals(emptyList<String>(), screen.texts())
    }

    @Test
    fun `a long one stays on the screen`() {
        banner.show("とても長いお知らせです。".repeat(20))
        screen.settle()
        banner.layer.looksLike("banner-long")
        val shown = banner.layer.getChildAt(0)
        assertEquals("inside the edges", true, shown.left >= 0 && shown.right <= banner.layer.width && shown.bottom <= banner.layer.height)
        assertEquals(emptyList<String>(), screen.cutOff())
    }
}
