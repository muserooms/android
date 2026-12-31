package io.github.muserooms.phone.sound

import io.github.muserooms.phone.EchoPhone
import io.github.muserooms.phone.calls.HandsFreeState
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallVoiceTest {
    private val events = CopyOnWriteArrayList<String>()

    private inner class Pipe : CallPipe {
        val caller = LinkedBlockingQueue<ShortArray>()
        val sent = CopyOnWriteArrayList<ShortArray>()
        override fun read() = caller.poll(5, TimeUnit.SECONDS)?.takeIf { it.isNotEmpty() }
        override fun write(samples: ShortArray) { sent += samples }
        override fun close() { events += "pipe closed"; caller += ShortArray(0) }
    }

    private inner class Speaker : CallSpeaker {
        val played = LinkedBlockingQueue<ShortArray>()
        override fun play(samples: ShortArray) { played += samples }
        override fun close() { events += "speaker closed" }
    }

    private inner class Mic : CallMic {
        val room = LinkedBlockingQueue<ShortArray>()
        override fun read() = room.poll(5, TimeUnit.SECONDS)?.takeIf { it.isNotEmpty() }
        override fun close() { events += "mic closed" }
    }

    private val pipe = Pipe()
    private val mic = Mic()
    private val speaker = Speaker()
    private val voice = CallVoice({ events += "pipe"; pipe }, { events += "speaker"; speaker }, { events += "mic"; mic })
    private val block = ShortArray(320)

    private fun soon(what: String, check: () -> Boolean) {
        val end = System.nanoTime() + 5_000_000_000
        while (!check()) { assertTrue(what, System.nanoTime() < end); Thread.sleep(5) }
    }

    @Test
    fun theMicIsOpenOnlyInACall() {
        assertEquals(0, events.size)
        voice.start()
        soon("the microphone opens") { "mic" in events }
        voice.stop()
        mic.room += block  // heard as the call ended: goes nowhere
        soon("the microphone closes") { "mic closed" in events }
        assertEquals(0, pipe.sent.size)
    }

    @Test
    fun bothWaysCarryTheCall() {
        voice.start()
        soon("the microphone opens") { "mic" in events }
        assertEquals(listOf("pipe", "speaker", "mic"), events.take(3))
        mic.room += block
        soon("the room is sent") { pipe.sent.isNotEmpty() }
        assertEquals(320, pipe.sent.single().size)
        pipe.caller += ShortArray(256)
        assertEquals(256, speaker.played.poll(5, TimeUnit.SECONDS)?.size)
        voice.stop()
        soon("the speaker closes") { "speaker closed" in events }
        assertFalse(voice.running)
    }

    @Test
    fun mutedSendsNothingAndEndsWithTheCall() {
        voice.start()
        voice.muted = true
        mic.room += block
        soon("the block is read") { mic.room.isEmpty() }
        voice.stop()
        assertEquals(0, pipe.sent.size)
        voice.callEnded()
        voice.start()
        assertFalse(voice.muted)
        voice.stop()
    }

    @Test
    fun whatTheOwnerChoseStaysWhileTheSoundIsOnThePhone() {
        val call = CallVoice({ pipe }, { speaker }, { mic }, recordsAll = { true })
        call.start()
        assertTrue(call.recording)
        call.recording = false
        call.muted = true
        call.stop()  // "Use iPhone"
        call.start()  // and back
        assertFalse(call.recording)
        assertTrue(call.muted)
        call.recording = true  // the button: the owner may go on recording at any time
        assertTrue(call.recording)
        call.stop()
        call.start()
        assertTrue(call.recording)
        call.stop()
        call.callEnded()
        call.start()
        assertTrue("the next call is recorded again", call.recording)
        assertFalse(call.muted)
        call.stop()
    }

    @Test
    fun aHeldCallCarriesNothingAndFreesTheMic() {
        voice.start()
        soon("the microphone opens") { "mic" in events }
        voice.held = true
        mic.room += ShortArray(320) { 5_000 }  // heard as the hold began
        soon("the microphone closes") { "mic closed" in events }
        pipe.caller += ShortArray(256) { 5_000 }
        assertTrue("the caller is not heard", speaker.played.poll(5, TimeUnit.SECONDS)!!.all { it == 0.toShort() })
        assertEquals(0, pipe.sent.size)
        assertTrue(voice.running)
        voice.held = false
        soon("the microphone opens again") { events.count { it == "mic" } == 2 }
        mic.room += block
        soon("the room is sent again") { pipe.sent.isNotEmpty() }
        voice.stop()
    }

    @Test
    fun theEarHearsBothEndsButNotAHeldCaller() {
        val heard = LinkedBlockingQueue<String>()
        val ear = object : CallEar {
            override fun room(samples: ShortArray) { heard += "room" }
            override fun caller(samples: ShortArray) { heard += "caller" }
            override fun close() { events += "ear closed" }
        }
        val call = CallVoice({ pipe }, { speaker }, { mic }, openEar = { ear })
        call.start()
        mic.room += block
        assertEquals("room", heard.poll(5, TimeUnit.SECONDS))
        pipe.caller += ShortArray(256)
        assertEquals("caller", heard.poll(5, TimeUnit.SECONDS))
        speaker.played.poll(5, TimeUnit.SECONDS)
        call.held = true
        mic.room += block
        soon("the ear closes with the microphone") { "ear closed" in events }
        heard.clear()
        pipe.caller += ShortArray(256)
        speaker.played.poll(5, TimeUnit.SECONDS)
        assertTrue(heard.isEmpty())
        call.stop()
    }

    @Test
    fun theTapeHasTheCallAndNothingSaidWhileMutedOrHeld() {
        val room = LinkedBlockingQueue<ShortArray>()
        val caller = LinkedBlockingQueue<ShortArray>()
        val tape = object : CallTape {
            override fun room(samples: ShortArray) { room += samples }
            override fun caller(samples: ShortArray) { caller += samples }
            override fun close() { events += "tape closed" }
            override val broken = false
        }
        val call = CallVoice({ pipe }, { speaker }, { mic }, recordsAll = { true }, openTape = { events += "tape opened"; tape })
        call.start()
        val loud = ShortArray(320) { i -> if (i % 2 == 0) 5_000 else -5_000 }
        mic.room += loud
        assertTrue(room.poll(5, TimeUnit.SECONDS)!!.any { it != 0.toShort() })
        call.muted = true
        mic.room += loud
        assertTrue(room.poll(5, TimeUnit.SECONDS)!!.all { it == 0.toShort() })
        pipe.caller += ShortArray(256)
        assertEquals(256, caller.poll(5, TimeUnit.SECONDS)?.size)
        speaker.played.poll(5, TimeUnit.SECONDS)
        call.recording = false
        pipe.caller += ShortArray(256)
        speaker.played.poll(5, TimeUnit.SECONDS)
        assertTrue(caller.isEmpty())
        call.recording = true
        pipe.caller += ShortArray(256)
        assertEquals("on again, into the same tape", 256, caller.poll(5, TimeUnit.SECONDS)?.size)
        assertEquals(1, events.count { it == "tape opened" })
        speaker.played.poll(5, TimeUnit.SECONDS)
        call.held = true
        pipe.caller += ShortArray(256)
        speaker.played.poll(5, TimeUnit.SECONDS)
        assertTrue(caller.isEmpty())
        call.stop()
        soon("the tape closes with the call") { "tape closed" in events }
    }

    @Test
    fun theCallSoundEndsWhenTheServiceGoesAway() {
        voice.start()
        pipe.caller += ShortArray(0)
        soon("stops by itself") { !voice.running }
        assertTrue("pipe closed" in events)
    }

    @Test
    fun withoutASpeakerThePipeIsLetGo() {
        val broken = CallVoice({ pipe }, { throw IOException("busy") }, { mic })
        broken.start()
        assertFalse(broken.running)
        assertEquals(listOf("pipe closed"), events.toList())
        CallVoice({ throw IOException("none") }, { speaker }, { mic }).also { it.start(); assertFalse(it.running) }
    }

    @Test
    fun theCallSoundEndsWhenTheMicStops() {
        val lost = CopyOnWriteArrayList<Boolean>()
        val call = CallVoice({ pipe }, { speaker }, { mic }, { lost += true })
        call.start()
        mic.room += ShortArray(0)
        soon("tells it") { lost.isNotEmpty() }
        assertFalse(call.running)
        soon("everything closes") { events.containsAll(listOf("mic closed", "pipe closed", "speaker closed")) }
        assertEquals(1, lost.size)
    }
}

class EchoPhoneTest {
    @Test
    fun theyTalkHereOnlyAfterTheAnswerAndWithTheSoundHere() {
        assertFalse(EchoPhone.talksHere(HandsFreeState(ringing = true, soundHere = true)))
        assertFalse(EchoPhone.talksHere(HandsFreeState(active = true)))
        assertTrue(EchoPhone.talksHere(HandsFreeState(active = true, soundHere = true)))
        // A second call rings while the first goes on.
        assertTrue(EchoPhone.talksHere(HandsFreeState(ringing = true, active = true, soundHere = true)))
    }
}
