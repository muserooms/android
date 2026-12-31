package io.github.muserooms.ui.call

import io.github.muserooms.R
import io.github.muserooms.state.CallFace
import io.github.muserooms.state.PhoneCaller
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallLookTest {
    private val hanako = PhoneCaller("Hanako", "Tokyo")
    private fun look(face: CallFace, now: Long = 0, micOff: Boolean = false) =
        CallLook.of(face, now, micOff) { id, args -> "$id ${args.joinToString()}".trim() }

    @Test
    fun onlyACallThatCanBeTakenHasButtons() {
        val here = look(CallFace.Ringing(hanako, canAnswer = true))
        assertEquals(listOf(CallAction.DECLINE, CallAction.ANSWER), here.buttons.map { it.action })
        assertEquals("${R.string.ring_here_from} Tokyo", here.sub)
        val there = look(CallFace.Ringing(hanako, canAnswer = false))
        assertTrue(there.buttons.isEmpty() && there.closes)
        assertEquals("${R.string.ring_on_iphone_from} Tokyo", there.sub)
    }

    @Test
    fun aCallGoingOnCountsAndSaysWhenNobodyHearsTheRoom() {
        val face = CallFace.Talking(hanako, since = 1_000, muted = false)
        assertEquals("0:42", look(face, 43_500).sub)
        assertEquals("${R.string.call_muted} 0:42", look(face.copy(muted = true), 43_500).sub)
        assertEquals("${R.string.call_mic_off} 0:42", look(face.copy(muted = true), 43_500, micOff = true).sub)
        assertEquals(CallLook.Tone.LIT, look(face.copy(muted = true)).buttons.first().tone)
        assertFalse(look(face).closes)
        assertEquals(listOf(CallAction.MUTE, CallAction.MUSE, CallAction.HANG_UP), look(face).buttons.map { it.action })
        assertEquals(listOf(CallAction.RECORD, CallAction.TO_PHONE), look(face).corners.let { listOf(it.start?.action, it.end?.action) })
    }

    @Test
    fun theCardSaysWhenItRecords() {
        fun button(on: Boolean) = CallLook.of(CallFace.Talking(hanako, 0, true), 0, false, recording = on) { _, _ -> "" }.corners.start!!
        assertEquals(CallLook.Tone.PLAIN to R.string.call_record, button(false).let { it.tone to it.label })
        assertEquals(CallLook.Tone.RECORDING to R.string.call_record_on, button(true).let { it.tone to it.label })
    }

    @Test
    fun aHeldCallSaysSoAndHasTheWayBack() {
        val held = CallLook.of(CallFace.Talking(hanako, since = 0, muted = true), 5_000, micOff = false, held = true) { id, _ -> "$id" }
        assertEquals("${R.string.call_held}", held.sub)
        assertEquals(listOf(CallAction.BACK, CallAction.HANG_UP), held.buttons.map { it.action })
    }

    @Test
    fun aCallerWithoutANameIsStillACall() {
        assertEquals("${R.string.call_unknown}", look(CallFace.Ringing(PhoneCaller(""), true)).name)
        assertEquals("${R.string.call_unknown}", look(CallFace.Ended(PhoneCaller(""), 0)).name)
    }

    @Test
    fun aWithheldNumberIsSaidInThePhonesWords() {
        val look = look(CallFace.Ringing(PhoneCaller("非通知設定"), true))
        assertEquals(listOf("非通知設定", "", "${R.string.ring_here}"), listOf(look.name, look.number, look.sub))
    }

    @Test
    fun theNumberShowsOnce() {
        fun ringing(caller: PhoneCaller) = look(CallFace.Ringing(caller, true))
        val number = "090-0000-0001"
        val here = ringing(hanako.copy(number = number))
        assertEquals(listOf("Hanako", number, ""), listOf(here.name, here.sub, here.number))
        // In the call it waits behind a tap on the name.
        assertEquals(number, look(CallFace.Talking(hanako.copy(number = number), 0, false)).number)
        // Without a name the number is the name; a name that is the number already is enough.
        assertEquals(number, ringing(PhoneCaller("", number = number)).name)
        assertEquals("", ringing(PhoneCaller("", number = number)).number)
        assertEquals("", ringing(PhoneCaller("+81 90 0000 0001", "Tokyo", number)).number)
    }

    @Test
    fun lengths() {
        assertEquals(listOf("0:00", "0:59", "12:05", "1:02:03"),
            listOf(-5L, 59_999L, 725_000L, 3_723_000L).map(CallLook::length))
    }

    @Test
    fun aCallToMakeAsksAndThenWaitsForThePhone() {
        fun out(name: String, placing: Boolean) = CallLook.callOut(name, "090-0000-0001", placing) { "$it" }
        val asking = out("Hanako", false)
        assertEquals(listOf(CallAction.CANCEL, CallAction.CALL), asking.buttons.map { it.action })
        assertEquals("Hanako" to "090-0000-0001", asking.name to asking.sub)
        assertEquals("090-0000-0001" to "${R.string.dialog_call_out_title}", out("", false).let { it.name to it.sub })
        assertTrue(out("Hanako", true).buttons.isEmpty())
        assertEquals("${R.string.call_calling}", out("Hanako", true).sub)
    }
}
