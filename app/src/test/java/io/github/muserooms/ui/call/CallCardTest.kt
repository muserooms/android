package io.github.muserooms.ui.call

import android.graphics.Bitmap
import android.view.View
import io.github.muserooms.state.CallFace
import io.github.muserooms.state.PhoneCaller
import io.github.muserooms.ui.OnScreen
import io.github.muserooms.ui.looksLike
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CallCardTest {
    private val screen = OnScreen()
    private val asked = mutableListOf<CallAction>()
    private val card = CallCard(screen.activity, 448, 436, Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888), View(screen.activity)) { asked += it }
        .also { it.setBackgroundColor(0xFF2A2530.toInt()); screen.show(it, 448, 436) }
    private val hanako = PhoneCaller("山田 花子", number = "090-0000-0001")

    private fun show(face: CallFace, now: Long = 0L, micOff: Boolean = false) {
        card.show(CallLook.of(face, now, micOff) { id, args -> screen.activity.getString(id, *args) })
        screen.settle()
    }

    @Test
    fun `a ringing call shows who it is and is answered or declined`() {
        show(CallFace.Ringing(hanako, canAnswer = true))
        assertTrue(screen.texts().toString(), "山田 花子" in screen.texts())
        card.looksLike("call-ringing")
        screen.tap("応答")
        screen.tap("拒否")
        assertEquals(listOf(CallAction.ANSWER, CallAction.DECLINE), asked)
    }

    @Test
    fun `without a name the card shows the number`() {
        show(CallFace.Ringing(PhoneCaller("", number = "090-0000-0001"), canAnswer = true))
        assertTrue(screen.texts().toString(), "090-0000-0001" in screen.texts())
    }

    @Test
    fun `while a call is recorded its button says so`() {
        fun talking(recording: Boolean) {
            card.show(CallLook.of(CallFace.Talking(hanako, since = 0L, muted = false), 61_000L, false, recording = recording) { id, args -> screen.activity.getString(id, *args) })
            screen.settle()
        }
        talking(false)
        screen.tap("録音")
        assertEquals(listOf(CallAction.RECORD), asked)
        talking(true)
        assertTrue(screen.texts().toString(), "録音中" in screen.texts())
        screen.tap("録音中")
        assertEquals(listOf(CallAction.RECORD, CallAction.RECORD), asked)
    }

    @Test
    fun `what the last call offered is gone in the next`() {
        show(CallFace.Ringing(hanako, canAnswer = true))
        show(CallFace.Ringing(hanako, canAnswer = false))
        assertFalse(screen.texts().toString(), "応答" in screen.texts())
    }
}
