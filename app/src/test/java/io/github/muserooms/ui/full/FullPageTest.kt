package io.github.muserooms.ui.full

import android.view.View
import io.github.muserooms.state.ChatMedia
import io.github.muserooms.talk.pictures.FullPictures
import io.github.muserooms.ui.OnScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class FullPageTest {
    private val screen = OnScreen()
    private val scope = CoroutineScope(Dispatchers.Main)
    private var changes = 0
    private val page = FullPage(screen.activity, screen.geo) { changes++ }.also { it.view.visibility = View.VISIBLE; screen.show(it.view) }
    private val left = mutableListOf<String>()

    private inner class Content(override val title: String, override val place: FullContent.Place? = null) : FullContent {
        override val view = View(screen.activity).apply { contentDescription = title }
        override fun gone() { left += title }
    }

    private inner class Feature : FullPage.Asker {
        var closed = 0
        override fun close() { closed++; page.hide(this) }
    }

    @After fun done() = scope.cancel()

    @Test fun `a feature has the page until it is closed, and what it showed goes after the fade`() {
        val feature = Feature()
        page.show(Content("map"), feature)
        assertTrue(page.isOpen)
        screen.tap("閉じる")
        assertEquals(1, feature.closed)
        assertFalse(page.isOpen)
        assertEquals("it is still fading", emptyList<String>(), left)
        screen.pass(500)
        assertEquals(listOf("map"), left)
    }

    @Test fun `another feature takes the page over, and the first one cannot close it any more`() {
        val first = Feature()
        val second = Feature()
        page.show(Content("map"), first)
        page.show(Content("chart"), second)
        assertEquals(1, first.closed)
        assertEquals(listOf("map"), left)
        page.hide(first)
        assertTrue(page.isOpen)
        screen.pass(500)
        assertEquals("the chart stays", listOf("map"), left)
    }

    @Test fun `pictures are stepped through with the buttons, which end where the pictures do`() {
        val pictures = FullPictures()
        pictures.have(listOf("a", "b").map { ChatMedia(it, ChatMedia.Kind.IMAGE, "workspace/$it.png") })
        PicturesPage(page, pictures) { m, place -> Content(m.id, place) }.follow(scope)
        pictures.open("a")
        screen.settle()
        assertTrue(screen.texts().toString(), "1 / 2" in screen.texts())
        assertTrue("nothing is before it", runCatching { screen.tap("前へ") }.isFailure)
        screen.tap("次へ")
        assertEquals("b", pictures.look.value.shown?.id)
        assertTrue("2 / 2" in screen.texts() && runCatching { screen.tap("次へ") }.isFailure)
        screen.tap("閉じる")
        assertNull(pictures.look.value.shown)
        assertFalse(page.isOpen)
    }

    @Test fun `a picture that cannot be had leaves no empty page`() {
        val pictures = FullPictures()
        pictures.have(listOf(ChatMedia("a", ChatMedia.Kind.IMAGE, "workspace/a.png")))
        PicturesPage(page, pictures) { _, _ -> null }.follow(scope)
        pictures.open("a")
        screen.settle()
        assertFalse(page.isOpen)
        assertNull(pictures.look.value.shown)
    }
}
