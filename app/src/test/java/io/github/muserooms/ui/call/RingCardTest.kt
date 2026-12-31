package io.github.muserooms.ui.call

import android.graphics.Bitmap
import android.os.SystemClock
import android.view.View
import io.github.muserooms.FakeControls
import io.github.muserooms.base.PreviewSamples
import io.github.muserooms.phone.CallOut
import io.github.muserooms.screen.Box
import io.github.muserooms.state.CallFace
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.PhoneCaller
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.homeState
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** When the card for a call comes and goes, and what it asks for. */
@RunWith(RobolectricTestRunner::class)
class RingCardTest {
    private val screen = OnScreen()
    private val scope = CoroutineScope(Dispatchers.Main)
    private val controls = FakeControls(homeState)
    private val told = mutableListOf<String>()
    private val host = object : RingHost {
        override fun touched() { told += "touched" }
        override fun withOwner(question: Any, action: () -> Unit) = action()
        override fun wake() { told += "wake" }
        override fun callComes() { told += "comes" }
        override fun callEnds() { told += "ends" }
        override fun noCall() = Unit
        override fun leaveTalkLook() { told += "leave talk" }
        override fun shownChanged() { told += "changed" }
    }
    private val picture = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
    private val card = RingCard(screen.activity, Box(0, 0, 448, 436), scope, picture, host, controls.state, controls, controls) { null }
        .also { screen.show(it.view, 448, 436); it.view.visibility = View.GONE }
    private val hanako = PhoneCaller("山田 花子", number = "090-0000-0001")
    private val ringing = homeState.copy(callFace = CallFace.Ringing(hanako, canAnswer = true))
    private val museCalls = homeState.copy(museCalling = true, museCallTopic = "明日の予定", museName = "Muse")

    @After
    fun done() {
        card.release()
        scope.cancel()
    }

    private fun show(st: MuseRoomsUiState) { controls.state.value = st; card.render(st); screen.settle() }

    @Test
    fun `a ringing phone wakes the screen once, and the rest makes room`() {
        show(ringing)
        show(ringing.copy(resting = true))
        assertTrue(card.shown)
        assertEquals(listOf("comes", "leave talk", "changed"), told)
        assertTrue(screen.texts().toString(), "山田 花子" in screen.texts())
        told.clear()
        show(homeState)
        assertFalse(card.shown)
        assertEquals(listOf("ends", "changed"), told)
    }

    /** A tap meant for the card lands a moment after it left. */
    @Test
    fun `the room stays held for a moment after the card`() {
        screen.pass(10_000)
        assertFalse(card.holdsRoom())
        show(ringing)
        assertTrue(card.holdsRoom())
        show(homeState)
        assertTrue(card.holdsRoom())
        screen.pass(10_000)
        assertFalse(card.holdsRoom())
    }

    @Test
    fun `closed by the owner it stays away for this ring, not for the next`() {
        show(ringing)
        screen.tap("閉じる")
        assertFalse(card.shown)
        show(ringing.copy(resting = false, museName = "x"))
        assertFalse(card.shown)
        show(homeState)
        show(ringing)
        assertTrue(card.shown)
    }

    @Test
    fun `in a talk with Muse only a call it holds shows`() {
        val talk = homeState.copy(callPhase = CallPhase.LISTENING, callFace = CallFace.Talking(hanako, SystemClock.elapsedRealtime(), false))
        show(talk)
        assertFalse(card.shown)
        show(talk.copy(phoneHeld = true))
        assertTrue(card.shown)
    }

    @Test
    fun `Muse's call names what it is about, and is answered or declined`() {
        show(museCalls)
        assertTrue(screen.texts().toString(), "Muse" in screen.texts() && screen.texts().any { "明日の予定" in it })
        screen.tap("応答")
        screen.tap("拒否")
        assertEquals(listOf("answer Muse", "decline Muse"), controls.asked)
    }

    @Test
    fun `Muse's call wakes a screen at rest`() {
        show(museCalls.copy(resting = true))
        assertTrue("wake" in told)
    }

    /** Every call Muse makes needs a yes of its own. */
    @Test
    fun `a call to make shows whom and which number, and the owner says yes or no`() {
        val samples = PreviewSamples.of(Locale.JAPANESE)
        for (button in listOf("発信", "キャンセル")) {
            val asked = scope.launch(Dispatchers.Unconfined) { CallOut.sample(samples) }
            show(homeState)
            assertTrue(screen.texts().toString(), samples.people.first() in screen.texts() && screen.texts().any { samples.number(1) in it && "携帯" in it })
            screen.tap(button)
            screen.until { asked.isCompleted }
            assertNull(CallOut.card.value)
            show(homeState)
            assertFalse(card.shown)
        }
        assertTrue("Muse is not asked", controls.asked.isEmpty())
    }

    /** The phone's own call matters more. */
    @Test
    fun `the phone goes before Muse`() {
        show(museCalls.copy(callFace = ringing.callFace))
        assertTrue(screen.texts().toString(), "山田 花子" in screen.texts())
    }
}
