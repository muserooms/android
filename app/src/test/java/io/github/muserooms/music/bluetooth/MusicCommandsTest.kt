package io.github.muserooms.music.bluetooth

import io.github.muserooms.assertRefused
import io.github.muserooms.music.MusicRig
import io.github.muserooms.music.QueueEntry
import io.github.muserooms.music.song
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What Muse's media commands do on the phone, and what she is told. */
class MusicCommandsTest {
    private val rig = MusicRig()
    private val device = rig.device
    private val music = rig.music
    private val pressed get() = device.player.pressed

    private fun run(name: String, vararg params: Pair<String, Any?>): JSONObject =
        music.commands.execute(name, JSONObject(params.toMap()))!!

    private fun playsSong(at: Long = 60_000L) { device.names(song("Song")); device.plays(at) }

    /** The phone does what a button says [after] a while; which one it is, is told by how often it was pressed. */
    private fun answers(after: Long, answer: (Int) -> Unit) {
        device.player.onPress = { val n = pressed.size; rig.steps.after(after) { answer(n) } }
    }

    @Test fun nextNamesTheTrackThePhoneWentTo() {
        playsSong()
        device.player.queue = listOf(QueueEntry("Song", queueId = 1), QueueEntry("Two", queueId = 2))
        device.events.changed()
        answers(900) { device.names(song("Two", "Singer")) }
        val told = run("media.next")
        assertEquals("Two", told.getString("title"))
        assertEquals("Singer", told.getString("artist"))
        assertEquals("sent", told.getString("result"))
    }

    @Test fun nextWithoutAnAnswerNamesTheListsNextTrackAfterTwoSeconds() {
        playsSong()
        device.player.queue = listOf(QueueEntry("Song", queueId = 1), QueueEntry("Two", queueId = 2))
        device.events.changed()
        val from = rig.steps.now
        val told = run("media.next")
        assertEquals("Two", told.getString("title"))
        assertFalse(told.has("artist"))
        assertEquals(2_000L, rig.steps.now - from)
    }

    @Test fun previousGoesOnToTheTrackBefore() {
        playsSong(60_000)
        // The first press only goes back to the start of this one.
        answers(300) { n -> if (n == 1) device.plays(0) else device.names(song("Before")) }
        assertEquals("Before", run("media.previous").getString("title"))
        assertEquals(listOf("previous", "previous"), pressed)
    }

    @Test fun previousNearTheStartIsPressedOnce() {
        playsSong(1_000)
        answers(300) { device.names(song("Before")) }
        assertEquals("Before", run("media.previous").getString("title"))
        assertEquals(listOf("previous"), pressed)
    }

    @Test fun previousJudgesByThePositionWhenThePhoneSaysNothing() {
        playsSong(60_000)
        run("media.previous")
        assertEquals(listOf("previous", "previous"), pressed)
        pressed.clear()
        device.plays(0)
        run("media.previous")
        assertEquals(listOf("previous"), pressed)
    }

    @Test fun restartDoesNotGoToTheTrackBefore() {
        playsSong(2_999)
        assertEquals("already at the start", run("media.restart").getString("result"))
        assertEquals(emptyList<String>(), pressed)
        rig.pass(1)
        assertEquals("Song", run("media.restart").getString("title"))
        assertEquals(listOf("previous"), pressed)
    }

    @Test fun anItemOfTheListIsPlayedTheWayThePhoneKnowsIt() {
        playsSong()
        device.player.queue = listOf(QueueEntry("One", queueId = 7), QueueEntry("Two", mediaId = "m2"), QueueEntry("Three"))
        device.events.changed()
        assertEquals("One", run("media.play_item", "index" to 1).getString("title"))
        run("media.play_item", "index" to 2)
        assertEquals(listOf("queue 7", "media m2"), pressed)
        assertRefused("unsupported") { run("media.play_item", "index" to 3) }
        assertRefused("invalid_params") { run("media.play_item", "index" to 4) }
    }

    @Test fun aPauseByMusePutsTheCardAwayAndOneOnTheCardDoesNot() {
        playsSong()
        music.orders.togglePlay()
        assertFalse(music.asked.voicePaused.value)
        rig.pass()
        run("media.play")
        rig.pass()
        device.plays(60_000)
        run("media.pause")
        rig.pass()
        assertTrue(music.asked.voicePaused.value)
        assertTrue(music.orders.stopping.value)
        assertEquals(listOf("pause", "play", "pause"), pressed)
        rig.pass(1_000)
        device.pauses(61_000)
        assertEquals("already in requested state", run("media.pause").getString("result"))
        rig.pass(1_000)
        device.plays(61_000)
        assertFalse(music.asked.voicePaused.value)
    }

    @Test fun playWhileItPlaysOnlyShowsTheCard() {
        playsSong()
        rig.pass(1_000)
        assertEquals("already in requested state", run("media.play").getString("result"))
        assertEquals(emptyList<String>(), pressed)
        assertEquals(rig.steps.now, music.asked.asked.value)
    }

    @Test fun playShowsAtOnceThatItPlays() {
        device.names(song("Song")); device.pauses(5_000)
        rig.pass(1_000)
        run("media.play")
        rig.pass()
        assertEquals(listOf("play"), pressed)
        assertEquals("playing", rig.state.playback)
    }

    @Test fun playDuringTheFadeOfAStopPlaysOn() {
        device.fadeMs = 1_500
        playsSong()
        run("media.pause")
        rig.pass(500)
        assertEquals("sent", run("media.play").getString("result"))
        rig.pass(5_000)
        assertEquals(listOf("play"), pressed)
    }

    @Test fun theListIsShownOnlyWhenThereIsOne() {
        playsSong()
        assertFalse(run("media.show_queue").getBoolean("available"))
        assertEquals(0L, music.asked.queueAsked.value)
        device.player.queue = listOf(QueueEntry("Song", queueId = 1))
        device.events.changed()
        assertEquals(1, run("media.show_queue").getInt("count"))
        assertEquals(rig.steps.now, music.asked.queueAsked.value)
        assertEquals("iPhone", run("media.queue").getString("device"))
        assertEquals("Song", run("media.now_playing").getString("title"))
        // Only looking is no order: the music still goes on after a phone call.
        assertEquals(0, music.orders.count)
    }

    @Test fun whatGoesOnPlayingIsShownAndCountsAsAnOrder() {
        device.player.queue = listOf(QueueEntry("Song", queueId = 1), QueueEntry("Two", queueId = 2))
        for (name in listOf("media.next", "media.previous", "media.restart", "media.play_item")) {
            playsSong()
            val before = music.orders.count
            rig.pass(1_000)
            val asked = rig.steps.now
            assertEquals(name, "sent", run(name, "index" to 2).getString("result"))
            assertTrue(name, music.asked.asked.value >= asked)
            assertEquals(name, before + 1, music.orders.count)
        }
        assertNull(music.commands.execute("media.unknown", JSONObject()))
    }

    @Test fun withoutAPhoneThereIsNothingToDoOrShow() {
        playsSong()
        device.connectedPhone = AudioPhone(false)
        device.events.changed()
        assertNull(music.commands.execute("media.play", JSONObject()))
        assertFalse(music.commands.showPlayer(5_000))
        assertNull(music.asked.askedMs)
    }

    @Test fun thePlayerIsShownForAsLongAsAsked() {
        playsSong()
        assertTrue(music.commands.showPlayer(5_000))
        assertEquals(5_000L, music.asked.askedMs)
        music.asked.hidePlayer()
        assertEquals(rig.steps.now, music.asked.putAway.value)
    }
}
