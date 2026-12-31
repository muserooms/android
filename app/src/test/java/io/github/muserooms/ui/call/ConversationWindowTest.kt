package io.github.muserooms.ui.call

import android.widget.FrameLayout
import io.github.muserooms.base.PreviewSamples
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.common.Fades
import io.github.muserooms.ui.common.mint
import io.github.muserooms.ui.looksLike
import java.util.Locale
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
class ConversationWindowTest {
    private val screen = OnScreen()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val samples = PreviewSamples.of(Locale.JAPANESE)
    private var taps = 0
    private val layer = FrameLayout(screen.activity).apply { setBackgroundColor(0xFF2A2530.toInt()) }
    private val window = ConversationWindow(screen.activity, screen.geo.glass, scope, Fades()) { taps++ }.also {
        it.placeCard(layer)
        it.placeContents(layer)
        screen.show(layer)
    }

    @After
    fun done() = scope.cancel()

    private fun opens() { window.slide(true); screen.pass(2_000) }
    private fun reads(text: String) = screen.texts().any { text in it }

    @Test
    fun `a conversation shows its chat, its words and what goes on`() {
        window.setName(samples.chat)
        window.setStatus("聞いています", mint)
        window.setWords("${samples.question}\n\n${samples.answer}")
        opens()
        assertTrue(screen.texts().toString(), reads(samples.chat) && reads(samples.answer) && reads("聞いています"))
        layer.looksLike("conversation")
    }

    /** The old words leave with the old chat: under the new name they would seem to belong to it. */
    @Test
    fun `a change of chats takes the old words away with the old name`() {
        window.setName("Main")
        window.setWords("old words")
        opens()
        window.setName(samples.chat)
        window.setWords("new words")
        assertTrue("on its way out it is still the old one", reads("Main") && reads("old words") && !reads("new words"))
        screen.pass(2_000)
        assertTrue(screen.texts().toString(), reads(samples.chat) && reads("new words") && !reads("old words"))
        assertEquals("back in its place", 0f, window.card.translationX)
    }

    @Test
    fun `of two changes at once the last one shows`() {
        window.setName("Main")
        opens()
        window.setName("First")
        window.setName("Second")
        window.setWords("words")
        screen.pass(2_000)
        assertTrue(screen.texts().toString(), reads("Second") && reads("words"))
        assertFalse(reads("First"))
    }

    @Test
    fun `an ending in the middle of a change leaves nothing half way`() {
        window.setName("Main")
        opens()
        window.setName(samples.chat)
        window.slide(false)
        window.reset()
        screen.pass(2_000)
        window.slide(true)
        screen.pass(2_000)
        assertTrue(reads(samples.chat))
        assertEquals(0f, window.card.translationX)
    }
}
