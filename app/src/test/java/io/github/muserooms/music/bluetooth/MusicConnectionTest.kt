package io.github.muserooms.music.bluetooth

import io.github.muserooms.music.FakeBinding
import io.github.muserooms.music.FakeSteps
import io.github.muserooms.music.MediaCommand
import io.github.muserooms.music.MusicRig
import io.github.muserooms.music.QueueEntry
import io.github.muserooms.music.song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Losing the Bluetooth app's media service and getting it back, and the phone's list from its folders. */
class MusicConnectionTest {
    private val rig = MusicRig()
    private val device = rig.device
    private val music = rig.music

    private fun item(id: String, title: String? = id, folder: Boolean = true, playable: Boolean = false, artist: String? = null) =
        MusicFolders.Item(id, title, artist, folder, playable)
    private fun loads(folder: String, vararg items: MusicFolders.Item) =
        device.bindings.last().folders.getValue(folder)(items.toList())
    /** The phone's folders down to the now-playing one, with [titles] in it. */
    private fun lists(vararg titles: String) {
        loads("root", item("phone"))
        loads("phone", item("library"), item("player/now_playing"))
        loads("player/now_playing", *titles.map { item("id $it", it, folder = false, playable = true) }.toTypedArray())
    }

    /** How long it took until each of the next [times] tries, all of which fail. */
    private fun waits(times: Int) = (1..times).map {
        val before = device.bindings.size
        val from = rig.steps.now
        while (device.bindings.size == before) rig.pass(1_000)
        device.events.failed()
        rig.steps.now - from
    }

    @Test fun withoutTheServiceItIsTriedLessAndLessOften() {
        device.events.suspended()
        assertEquals(listOf(2_000L, 4_000L, 8_000L, 16_000L, 32_000L, 60_000L, 60_000L), waits(7))
        assertTrue(device.bindings.none { it.open })
    }

    @Test fun onceConnectedTheWaitsStartOver() {
        device.events.suspended()
        waits(5)
        rig.pass(60_000)
        device.answers()
        device.events.ended()
        assertEquals(listOf(2_000L, 4_000L), waits(2))
    }

    @Test fun aPhoneThatComesIsNotKeptWaiting() {
        device.events.suspended()
        waits(6)
        val before = device.bindings.size
        music.phoneChanged(connected = true)
        assertEquals(before + 1, device.bindings.size)
        // The wait that was going on is over: no second connection.
        rig.pass(120_000)
        assertEquals(before + 1, device.bindings.size)
        device.events.failed()
        assertEquals(listOf(2_000L), waits(1))
    }

    @Test fun losingTheServiceTakesTheMusicOffTheScreen() {
        device.names(song("Song")); device.plays(5_000)
        assertTrue(rig.state.active)
        device.events.suspended()
        assertFalse(rig.state.active)
        assertNull(rig.state.title)
        assertNull(rig.position)
        assertFalse(device.player.followed)
        music.orders.togglePlay()
        music.orders.next()
        rig.pass()
        assertEquals(emptyList<String>(), device.player.pressed)
        assertNull(music.commands.execute(MediaCommand.NEXT, org.json.JSONObject()))
    }

    @Test fun theMusicIsBackWithTheService() {
        device.names(song("Song")); device.plays(5_000)
        device.events.ended()
        rig.pass(2_000)
        device.answers()
        assertEquals("Song", rig.state.title)
        assertEquals("playing", rig.state.playback)
        assertTrue(device.player.followed)
    }

    @Test fun aServiceWithoutAPlayerIsTriedAgain() {
        val steps = FakeSteps()
        var opened = 0
        var events: MusicEvents? = null
        val connection = MusicConnection(steps, MusicFolders {}, { e -> events = e; opened++; FakeBinding(null) }, object : MusicConnection.Room {
            override fun said() = Unit
            override fun changed() = Unit
            override fun lost() = Unit
        })
        connection.connect()
        events!!.connected()
        assertNull(connection.session)
        assertEquals(1, opened)
        steps.pass(2_000)
        assertEquals(2, opened)
    }

    // ---- The list ----

    @Test fun thePhonesFolderIsTheListWhenItsPlayerHasNone() {
        lists("One", "Two")
        assertEquals(listOf("One", "Two"), rig.state.queue.map { it.title })
        assertEquals(listOf("id One", "id Two"), rig.state.queue.map { it.mediaId })
        device.player.queue = listOf(QueueEntry("From the player", queueId = 1))
        device.events.changed()
        assertEquals(listOf("From the player"), rig.state.queue.map { it.title })
    }

    @Test fun onlyWhatCanBePlayedIsInTheList() {
        loads("root", item("Now Playing"))
        loads("Now Playing", item("a", folder = false, playable = true, artist = " "), item("b", folder = false))
        assertEquals(listOf(QueueEntry("a", null, mediaId = "a")), rig.state.queue)
    }

    @Test fun thePhonesLibraryIsNotWalked() {
        lists("One")
        assertEquals(setOf("root", "phone", "player/now_playing"), device.bindings.last().folders.keys)
    }

    @Test fun aPhoneThatLeftTakesItsListWithIt() {
        lists("One")
        music.phoneChanged(connected = false)
        music.publish()
        assertEquals(emptyList<QueueEntry>(), rig.state.queue)
        // The next phone's list is read.
        lists("Two")
        assertEquals(listOf("Two"), rig.state.queue.map { it.title })
    }

    @Test fun aListFromTheLastConnectionDoesNotCount() {
        lists("One")
        val late = device.bindings.last().folders.getValue("player/now_playing")
        device.events.suspended()
        rig.pass(2_000)
        device.answers()
        late(listOf(item("old", folder = false, playable = true)))
        music.publish()
        assertEquals(emptyList<QueueEntry>(), rig.state.queue)
    }
}
