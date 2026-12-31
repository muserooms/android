package io.github.muserooms.ui.call

import io.github.muserooms.FakeControls
import io.github.muserooms.state.CallFailure
import io.github.muserooms.state.CallFailure.Why
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.homeState
import io.github.muserooms.ui.looksLike
import io.github.muserooms.ui.settings.MuseCards
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CallFailureCardTest {
    private val screen = OnScreen()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val controls = FakeControls(homeState)

    init {
        val card = CallFailureCard(screen.activity, MuseCards(screen.activity, screen.geo.scale) {}, controls.state, controls) {}
        scope.launch { card.follow() }
        screen.settle()
    }

    @After
    fun done() = scope.cancel()

    private fun fail(failure: CallFailure?) { controls.state.value = homeState.copy(callFailure = failure); screen.settle() }

    @Test
    fun `it says what went wrong, and talks again with one press`() {
        fail(CallFailure(Why.SERVER, status = 500))
        assertTrue(screen.texts().toString(), screen.texts().any { "500" in it })
        screen.dialog!!.looksLike("failure-server")
        screen.tap("もう一度話す")
        assertTrue("talk" in controls.asked)
        assertNull(screen.dialog)
    }

    @Test
    fun `for a side chat that is gone it names it and offers the main one`() {
        fail(CallFailure(Why.CHAT_GONE, chat = "料理"))
        assertTrue(screen.texts().toString(), screen.texts().any { "料理" in it })
        screen.dialog!!.looksLike("failure-chat-gone")
        screen.tap("メインで話す")
        assertTrue("talk" in controls.asked)
    }

    @Test
    fun `closing it only closes it`() {
        fail(CallFailure(Why.UNREACHABLE))
        screen.tap("閉じる")
        assertEquals(listOf("close failure"), controls.asked)
    }

    @Test
    fun `it goes by itself after half a minute`() {
        fail(CallFailure(Why.BROKEN_OFF))
        screen.pass(29_000)
        assertNotNull(screen.dialog)
        assertTrue(controls.asked.isEmpty())
        screen.pass(2_000)
        assertEquals(listOf("close failure"), controls.asked)
    }

    /** The screen goes, not the failure: the next screen tells it. */
    @Test
    fun `taken away with its screen, the failure stays`() {
        fail(CallFailure(Why.UNREACHABLE))
        scope.cancel()
        screen.settle()
        assertNull(screen.dialog)
        assertTrue(controls.asked.isEmpty())
    }
}
