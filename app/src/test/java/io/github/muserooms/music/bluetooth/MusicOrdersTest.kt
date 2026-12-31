package io.github.muserooms.music.bluetooth

import io.github.muserooms.music.MusicRig
import io.github.muserooms.music.song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The phone's music around a phone call: whether it played before, and how it goes on. */
class MusicOrdersTest {
    private val rig = MusicRig()
    private val device = rig.device
    private val orders = rig.music.orders

    init { device.names(song("Song")) }

    @Test fun musicThatPlayedIsStoppedForTheCall() {
        device.plays()
        rig.pass(3_001)
        assertTrue(orders.pauseForPhone())
        rig.pass()
        assertEquals(listOf("pause"), device.player.pressed)
        assertTrue(orders.stopping.value)
        assertEquals("that is no order of the owner's", 0, orders.count)
    }

    @Test fun theRingtoneIsStoppedButIsNoMusic() {
        device.plays()
        rig.pass(3_000)
        assertFalse(orders.pauseForPhone())
        rig.pass()
        assertEquals(listOf("pause"), device.player.pressed)
    }

    @Test fun musicThePhoneStoppedItselfForTheCallCounts() {
        device.plays()
        rig.pass(60_000)
        device.pauses(60_000)
        rig.pass(2_999)
        assertTrue(orders.pauseForPhone())
        rig.pass(1)
        assertFalse(orders.pauseForPhone())
        assertEquals(emptyList<String>(), device.player.pressed)
    }

    @Test fun musicTheOwnerStoppedJustBeforeTheCallDoesNot() {
        device.plays()
        rig.pass(60_000)
        orders.togglePlay()
        rig.pass(1_000)
        assertFalse(orders.pauseForPhone())
    }

    @Test fun withoutMusicOrAPhoneThereIsNothingToStop() {
        assertFalse(orders.pauseForPhone())
        device.plays()
        rig.pass(60_000)
        device.connectedPhone = AudioPhone(false)
        device.events.changed()
        assertFalse(orders.pauseForPhone())
        orders.resumeAfterPhone()
        rig.pass()
        assertEquals(emptyList<String>(), device.player.pressed)
    }

    @Test fun afterTheCallItPlaysOn() {
        device.plays()
        rig.pass(60_000)
        orders.pauseForPhone()
        rig.pass(20_000)
        device.pauses(60_000)
        rig.pass(2_000)
        orders.resumeAfterPhone()
        rig.pass()
        assertEquals(listOf("pause", "play"), device.player.pressed)
        assertEquals("playing", rig.state.playback)
        assertFalse(orders.stopping.value)
    }

    @Test fun aPhoneStuckAtPlayingIsConnectedAnewBeforeItPlaysOn() {
        device.streaming = true
        device.plays()
        rig.pass(60_000)
        // The call: the phone stops the sound and says nothing.
        device.onPhone = true
        device.streaming = false
        rig.music.publish()
        rig.pass(20_000)
        device.onPhone = false
        orders.resumeAfterPhone()
        rig.pass()
        assertEquals(1, device.renewed)
        assertEquals(emptyList<String>(), device.player.pressed)
        rig.pass(5_000)
        assertEquals(listOf("play"), device.player.pressed)
    }

    @Test fun theButtonsCountAsOrders() {
        device.plays()
        orders.next(); orders.previous(); orders.togglePlay()
        rig.pass()
        assertEquals(listOf("next", "previous", "pause"), device.player.pressed)
        assertEquals(3, orders.count)
    }
}
