package io.github.muserooms.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceEnrollmentTest {
    private var now = 0L
    private val saved = mutableListOf<String>()
    private val cues = mutableListOf<VoiceEnrollment.Cue>()
    private val enrollment = VoiceEnrollment({ now }, { cues += it }) { person, _ -> saved += person }

    private fun say(vararg parts: List<ByteArray>) = parts.toList().flatten().forEach { now += 20; enrollment.hear(it) }
    private fun phrase() = say(tone(1_000, 80), tone(800, 4_000), tone(1_000, 80))

    @Test fun countsUpToTheEndAndThenStops() {
        assertTrue(enrollment.begin("owner", listOf("ねえミューズ"), 3))
        assertFalse("one at a time", enrollment.begin("other", listOf("ねえミューズ"), 3))
        phrase()
        assertEquals(1, enrollment.session.value!!.done)
        assertEquals(VoiceEnrollment.Hint.HEARD, enrollment.session.value!!.hint)
        phrase(); phrase(); phrase()
        assertEquals(List(3) { "owner" }, saved)
        assertTrue(enrollment.session.value!!.finished)
        assertFalse(enrollment.active)
        assertEquals(listOf(VoiceEnrollment.Cue.BEGIN, VoiceEnrollment.Cue.TAKEN, VoiceEnrollment.Cue.TAKEN, VoiceEnrollment.Cue.DONE), cues)
    }

    @Test fun severalPhrasesComeInTurnTheSecondHalfFromAcrossTheRoom() {
        enrollment.begin("talk", listOf("a", "b", "c"), 4)
        val all = enrollment.session.value!!
        assertEquals(listOf("a", "b", "c", "a", "a"), (0..4).map { all.copy(done = it).phrase })
        assertEquals(listOf(VoiceEnrollment.Place.NEAR, VoiceEnrollment.Place.NEAR, VoiceEnrollment.Place.ACROSS, VoiceEnrollment.Place.ACROSS), all.lines.map { it.place })
        enrollment.end()
        assertFalse(enrollment.begin("talk", listOf("a", " "), 4))
    }

    @Test fun eachLineIsKeptWhereItBelongs() {
        val near = VoiceEnrollment.Place.NEAR
        enrollment.begin(listOf(VoiceEnrollment.Line("word", "x", near), VoiceEnrollment.Line("word", "x", near), VoiceEnrollment.Line("talk", "y", near)))
        phrase()
        assertFalse(enrollment.session.value!!.changed)
        phrase()
        assertTrue(enrollment.session.value!!.changed)
        phrase()
        assertEquals(listOf("word", "word", "talk"), saved)
    }

    @Test fun theSoundOfTheDeviceIsNotTaken() {
        enrollment.begin("owner", listOf("x"), 3)
        say(tone(560, 6_000), tone(1_500, 80))
        assertTrue(saved.isEmpty())
        phrase()
        assertEquals(1, saved.size)
    }

    @Test fun nothingIsKeptOutsideASession() {
        phrase()
        enrollment.begin("owner", listOf("x"), 3)
        enrollment.end()
        phrase()
        assertTrue(saved.isEmpty())
    }

    @Test fun givesTheMicrophoneBackWhenNobodySpeaks() {
        enrollment.begin("owner", listOf("x"), 3)
        say(tone(95_000, 80))
        assertNull(enrollment.session.value)
    }

    @Test fun whatCannotBeUsedIsAskedForAgainWithTheReason() {
        val tooLoud = List(40) { ByteArray(960) { i -> if (i % 2 == 0) 0xFF.toByte() else 0x7F } }
        enrollment.begin("owner", listOf("x"), 2)
        say(tone(2_000, 80), tone(120, 4_000), tone(1_000, 80))
        assertEquals(VoiceEnrollment.Hint.SHORT, enrollment.session.value!!.hint)
        say(tooLoud, tone(1_000, 80))
        assertEquals(VoiceEnrollment.Hint.TOO_LOUD, enrollment.session.value!!.hint)
        say(tone(3_000, 4_000))
        assertEquals(VoiceEnrollment.Hint.LONG, enrollment.session.value!!.hint)
        assertEquals(0, enrollment.session.value!!.done)
        assertTrue(saved.isEmpty())
        assertEquals("no sound for these", listOf(VoiceEnrollment.Cue.BEGIN), cues)
    }

    @Test fun anImpossibleNumberOfTimesIsRefused() {
        for (needed in listOf(0, -1, VoiceEnrollment.MOST + 1)) assertFalse(enrollment.begin("owner", listOf("x"), needed))
        assertFalse(enrollment.begin("owner", emptyList(), 3))
        assertNull(enrollment.session.value)
        assertTrue(cues.isEmpty())
    }

    @Test fun itEndsWithoutAnySoundToo() {
        assertFalse(enrollment.endedIdle())
        enrollment.begin("owner", listOf("Hey Muse"), 3)
        now += 89_000
        assertFalse(enrollment.endedIdle())
        now += 2_000
        assertTrue(enrollment.endedIdle())
        assertFalse(enrollment.active)
    }
}
