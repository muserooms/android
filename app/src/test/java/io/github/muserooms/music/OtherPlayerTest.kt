package io.github.muserooms.music

import android.media.session.PlaybackState
import io.github.muserooms.assertRefused
import io.github.muserooms.music.bluetooth.MusicOrders
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Muse's music commands for a player app on this device. */
class OtherPlayerTest {
    private companion object {
        const val ALL = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or
            PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_SEEK_TO or PlaybackState.ACTION_SKIP_TO_QUEUE_ITEM
    }
    private val done = mutableListOf<String>()
    private val player = object : OtherPlayer {
        override val app = "com.example.player"
        override var state: OtherPlayer.State? = OtherPlayer.State(PlaybackState.STATE_PLAYING, ALL, 12)
        override val title = "Second"
        override val artist = "Band"
        override var queue = listOf(QueueEntry("First", "Band", 11), QueueEntry("Second", "Band", 12), QueueEntry("Third", "Band", null))
        override val queueTitle = "Mix"
        override fun play() { done += "play" }
        override fun pause() { done += "pause" }
        override fun next() { done += "next" }
        override fun previous() { done += "previous" }
        override fun restart() { done += "restart" }
        override fun playItem(id: Long) { done += "item $id" }
    }
    private val fade = object : MusicOrders.Fade {
        override fun out(playing: () -> Boolean, stop: () -> Unit) { done += "fade ${playing()}"; stop() }
        override fun cancel() { done += "no fade" }
    }
    private fun run(name: String, vararg params: Pair<String, Any>) = OtherPlayer.run(player, name, JSONObject(params.toMap()), fade)
    private fun state(playback: Int, can: Long = ALL) { player.state = OtherPlayer.State(playback, can, 12) }

    @Test fun eachCommandPressesItsButton() {
        for (name in listOf("next", "previous", "restart")) assertEquals("sent", run("media.$name")["result"])
        assertEquals("sent", run("media.pause")["result"])
        state(PlaybackState.STATE_PAUSED)
        assertEquals("sent", run("media.play")["result"])
        // The music fades out, and a fade under way must not stop what plays again.
        assertEquals(listOf("next", "previous", "restart", "fade true", "pause", "no fade", "play"), done)
    }

    @Test fun whatIsSoAlreadyIsLeftAlone() {
        assertEquals("already in requested state", run("media.play")["result"])
        state(PlaybackState.STATE_PAUSED)
        assertEquals("already in requested state", run("media.pause")["result"])
        assertTrue(done.isEmpty())
    }

    @Test fun whatThePlayerCannotDoIsSaid() {
        state(PlaybackState.STATE_PAUSED, can = PlaybackState.ACTION_PLAY)
        for (name in listOf("media.next", "media.previous", "media.restart")) assertRefused("unsupported") { run(name) }
        assertRefused("unsupported") { run("media.play_item", "index" to 1) }
        assertRefused("unsupported") { run("media.shuffle") }
        assertRefused("unavailable") { run("media.show_queue") }
        player.state = null
        assertRefused("unavailable") { run("media.play") }
        assertTrue(done.isEmpty())
    }

    @Test fun nowPlayingTellsTheTrack() {
        assertEquals("playing Second Band", run("media.now_playing").let { "${it["state"]} ${it["title"]} ${it["artist"]}" })
        val names = mapOf(PlaybackState.STATE_FAST_FORWARDING to "playing", PlaybackState.STATE_PAUSED to "paused", PlaybackState.STATE_STOPPED to "stopped",
            PlaybackState.STATE_BUFFERING to "buffering", PlaybackState.STATE_ERROR to "error", PlaybackState.STATE_NONE to "unknown")
        for ((playback, name) in names) { state(playback); assertEquals(name, run("media.now_playing")["state"]) }
        player.state = null
        assertEquals("unknown", run("media.now_playing")["state"])
    }

    @Test fun theQueueIsNumberedFromOneAndItsItemsPlay() {
        val queue = run("media.queue")
        assertEquals("3 2 Mix com.example.player", "${queue["count"]} ${queue["current_index"]} ${queue["queue_title"]} ${queue["package"]}")
        assertEquals("First", run("media.play_item", "index" to 1)["title"])
        assertEquals(listOf("item 11"), done)
        assertRefused("unsupported") { run("media.play_item", "index" to 3) }
        assertRefused("invalid_params") { run("media.play_item", "index" to 4) }
        player.queue = emptyList()
        assertEquals(false, run("media.queue")["available"])
    }
}
