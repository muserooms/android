package io.github.muserooms.music

import android.media.session.PlaybackState
import io.github.muserooms.muse.protocol.CommandFailure
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class BluetoothMusicModelTest {
    private val playing = BluetoothMusicState(
        session = true, phoneConnected = true, device = "iPhone", playback = "playing",
        title = "Song", artist = "Band", album = "Record", durationMs = 200_000L,
        positionMs = 60_000L, positionAt = 1_000L,
    )

    private val queue = listOf(
        QueueEntry("One", "A", queueId = 10L),
        QueueEntry("Song", "Band", queueId = 11L),
        QueueEntry("Three", null, queueId = 12L),
    )

    @Test fun namesPlaybackStates() {
        assertEquals("playing", BluetoothMusicModel.playbackName(PlaybackState.STATE_PLAYING))
        assertEquals("playing", BluetoothMusicModel.playbackName(PlaybackState.STATE_FAST_FORWARDING))
        assertEquals("playing", BluetoothMusicModel.playbackName(PlaybackState.STATE_REWINDING))
        assertEquals("paused", BluetoothMusicModel.playbackName(PlaybackState.STATE_PAUSED))
        assertEquals("stopped", BluetoothMusicModel.playbackName(PlaybackState.STATE_STOPPED))
        assertEquals("buffering", BluetoothMusicModel.playbackName(PlaybackState.STATE_SKIPPING_TO_NEXT))
        assertEquals("error", BluetoothMusicModel.playbackName(PlaybackState.STATE_ERROR))
        assertEquals("unknown", BluetoothMusicModel.playbackName(PlaybackState.STATE_NONE))
        assertEquals("unknown", BluetoothMusicModel.playbackName(null))
    }

    @Test fun nowPlayingReportsTheTrack() {
        val json = BluetoothMusicModel.nowPlayingJson(playing.copy(hasArt = true, queue = queue), now = 11_000L)
        assertEquals("bluetooth", json.getString("source"))
        assertEquals("iPhone", json.getString("device"))
        assertEquals("playing", json.getString("state"))
        assertEquals("Song", json.getString("title"))
        assertEquals("Band", json.getString("artist"))
        assertEquals("Record", json.getString("album"))
        assertEquals(70L, json.getLong("position_seconds"))
        assertEquals(200L, json.getLong("duration_seconds"))
        assertTrue(json.getBoolean("has_art"))
        assertEquals(3, json.getInt("queue_size"))
    }

    @Test fun nowPlayingLeavesOutWhatIsUnknown() {
        val json = BluetoothMusicModel.nowPlayingJson(
            BluetoothMusicState(session = true, phoneConnected = true, playback = "paused", title = "Song"), now = 5L,
        )
        assertFalse(json.has("artist"))
        assertFalse(json.has("album"))
        assertFalse(json.has("device"))
        assertFalse(json.has("position_seconds"))
        assertFalse(json.has("duration_seconds"))
        assertFalse(json.getBoolean("has_art"))
    }

    @Test fun positionMovesOnlyWhilePlayingAndStopsAtTheEnd() {
        assertEquals(65_000L, BluetoothMusicModel.position(playing, 6_000L))
        assertEquals(60_000L, BluetoothMusicModel.position(playing.copy(playback = "paused"), 6_000L))
        assertEquals(200_000L, BluetoothMusicModel.position(playing, 1_000_000L))
        assertEquals(70_000L, BluetoothMusicModel.position(playing.copy(speed = 2f), 6_000L))
        assertNull(BluetoothMusicModel.position(playing.copy(positionMs = null), 6_000L))
    }

    @Test fun formatsTimes() {
        assertEquals("0:00", BluetoothMusicModel.clock(0L))
        assertEquals("3:05", BluetoothMusicModel.clock(185_400L))
        assertEquals("1:02:09", BluetoothMusicModel.clock(3_729_000L))
    }

    @Test fun findsTheCurrentQueueItem() {
        // The active id names another title: the title decides.
        assertEquals(1, BluetoothMusicModel.currentIndex(queue, 12L, "Song", "Band"))
        assertEquals(2, BluetoothMusicModel.currentIndex(queue, 12L, "Three", null))
        val repeated = listOf(QueueEntry("Song", "Band", queueId = 1L), QueueEntry("Song", "Band", queueId = 2L))
        assertEquals(1, BluetoothMusicModel.currentIndex(repeated, 2L, "Song", "Band"))
        assertEquals(1, BluetoothMusicModel.currentIndex(queue, null, "Song", "Band"))
        assertEquals(1, BluetoothMusicModel.currentIndex(queue, 99L, "Song", null))
        assertNull(BluetoothMusicModel.currentIndex(queue, null, "Other", "Band"))
        assertNull(BluetoothMusicModel.currentIndex(queue, null, null, null))
        val twice = listOf(QueueEntry("Song", "Cover"), QueueEntry("Song", "Band"))
        assertEquals(1, BluetoothMusicModel.currentIndex(twice, null, "Song", "Band"))
    }

    @Test fun queueListsItemsFromOne() {
        val json = BluetoothMusicModel.queueJson(queue, current = 1, queueTitle = "Mix")
        assertTrue(json.getBoolean("available"))
        assertEquals(3, json.getInt("count"))
        assertEquals("Mix", json.getString("queue_title"))
        assertEquals(2, json.getInt("current_index"))
        val items = json.getJSONArray("items")
        assertEquals(3, items.length())
        assertEquals(1, items.getJSONObject(0).getInt("index"))
        assertEquals("One", items.getJSONObject(0).getString("title"))
        assertFalse(items.getJSONObject(0).getBoolean("current"))
        assertTrue(items.getJSONObject(1).getBoolean("current"))
        assertFalse(items.getJSONObject(2).has("artist"))
        assertFalse(json.has("note"))
    }

    @Test fun queueSaysWhenThePhoneSharesNone() {
        val json = BluetoothMusicModel.queueJson(emptyList(), current = null, queueTitle = null)
        assertFalse(json.getBoolean("available"))
        assertEquals(0, json.getInt("count"))
        assertEquals(0, json.getJSONArray("items").length())
        assertEquals(BluetoothMusicModel.NO_QUEUE_NOTE, json.getString("note"))
    }

    @Test fun longQueuesShowAWindowAroundTheCurrentItem() {
        val long = (1..120).map { QueueEntry("T$it") }
        val json = BluetoothMusicModel.queueJson(long, current = 40, queueTitle = null, max = 50)
        val items = json.getJSONArray("items")
        assertEquals(50, items.length())
        assertEquals(36, items.getJSONObject(0).getInt("index"))
        assertEquals(41, json.getInt("current_index"))
        assertEquals("Showing items 36-85 of 120.", json.getString("note"))
        assertEquals(1, BluetoothMusicModel.queueJson(long, current = 2, queueTitle = null, max = 50)
            .getJSONArray("items").getJSONObject(0).getInt("index"))
        assertEquals(71, BluetoothMusicModel.queueJson(long, current = 119, queueTitle = null, max = 50)
            .getJSONArray("items").getJSONObject(0).getInt("index"))
    }

    @Test fun picksAQueueEntryByIndex() {
        val (i, e) = BluetoothMusicModel.pickEntry(queue, JSONObject().put("index", 3))
        assertEquals(3, i)
        assertEquals("Three", e.title)
        for (bad in listOf(null, 0, 4, 1.5, "2")) {
            assertEquals("invalid_params", failure { BluetoothMusicModel.pickEntry(queue, JSONObject().put("index", bad)) }.code)
        }
        assertEquals("unsupported", failure { BluetoothMusicModel.pickEntry(emptyList(), JSONObject().put("index", 1)) }.code)
    }

    @Test fun cardShowsWhilePlayingAndAWhileAfter() {
        val start = BluetoothMusicModel.advance(BluetoothMusicState(), playing, now = 1_000L)
        assertEquals(1_000L, start.playingSeenAt)
        assertTrue(BluetoothMusicModel.cardVisible(start, 1_000L))
        val paused = BluetoothMusicModel.advance(start, playing.copy(playback = "paused"), now = 5_000L)
        assertEquals("it played until the pause, though nothing was read meanwhile", 5_000L, paused.playingSeenAt)
        assertTrue("the notice line does not blink between tracks", BluetoothMusicModel.playingNow(paused, 5_000L + BluetoothMusicModel.PLAYING_GAP_MS - 1))
        assertEquals("the pause goes on", 5_000L, BluetoothMusicModel.advance(paused, paused, now = 9_000L).playingSeenAt)
        assertTrue(BluetoothMusicModel.cardVisible(paused, 5_000L + BluetoothMusicModel.CARD_LINGER_MS - 1))
        assertFalse(BluetoothMusicModel.cardVisible(paused, 5_000L + BluetoothMusicModel.CARD_LINGER_MS))
        // Playing again starts the wait over.
        val again = BluetoothMusicModel.advance(paused, playing, now = 500_000L)
        assertTrue(BluetoothMusicModel.cardVisible(again, 500_000L))
    }

    @Test fun cardHidesWithoutAPhoneOrATrack() {
        val start = BluetoothMusicModel.advance(BluetoothMusicState(), playing, now = 1_000L)
        val gone = BluetoothMusicModel.advance(start, playing.copy(phoneConnected = false, playback = "paused"), now = 2_000L)
        assertNull(gone.playingSeenAt)
        assertFalse(BluetoothMusicModel.cardVisible(gone, 2_000L))
        assertFalse(BluetoothMusicModel.cardVisible(start.copy(session = false), 1_000L))
        assertFalse(BluetoothMusicModel.cardVisible(start.copy(title = " "), 1_000L))
        // Paused before MuseRooms ever saw it play: nothing to linger after.
        assertFalse(BluetoothMusicModel.cardVisible(playing.copy(playback = "paused"), 1_000L))
    }

    @Test fun findsTheNowPlayingFolder() {
        assertTrue(BluetoothMusicModel.isNowPlayingFolder("NOW_PLAYING", null))
        assertTrue(BluetoothMusicModel.isNowPlayingFolder("NOW_PLAYING:AA:BB", null))
        assertTrue(BluetoothMusicModel.isNowPlayingFolder("x1", "Now Playing"))
        assertFalse(BluetoothMusicModel.isNowPlayingFolder("PLAYER1", "Music"))
        assertFalse(BluetoothMusicModel.isNowPlayingFolder(null, null))
    }

    private fun failure(block: () -> Unit): CommandFailure {
        try { block() } catch (e: CommandFailure) { return e }
        fail("expected CommandFailure")
        throw AssertionError()
    }

    @Test fun thePlaylistViewShowsWhatFitsAroundTheCurrentItem() {
        assertEquals(listOf(null, null, null, null), BluetoothMusicModel.queueWindow(3, current = 2, rows = 4))
        assertEquals(listOf(1, 2, 3, 4), BluetoothMusicModel.queueWindow(10, current = 0, rows = 4))
        assertEquals(listOf(6, 7, 8, 9), BluetoothMusicModel.queueWindow(10, current = 5, rows = 4))
        assertEquals(listOf(9, null, null, null), BluetoothMusicModel.queueWindow(10, current = 8, rows = 4))
        assertEquals(listOf(0, 1, 2, 3), BluetoothMusicModel.queueWindow(10, current = null, rows = 4))
        assertTrue(BluetoothMusicModel.queueWindow(0, current = null, rows = 4).isEmpty())
        assertTrue(BluetoothMusicModel.queueWindow(5, current = 1, rows = 0).isEmpty())
    }

    @Test fun cardFrontOnlyForAWhile() {
        val s = BluetoothMusicState(session = true, phoneConnected = true, playback = "playing", title = "Song", artist = "Band")
        assertTrue(BluetoothMusicModel.cardFront(s, 1_000L, 1_000L + BluetoothMusicModel.CARD_FRONT_MS))
        assertFalse(BluetoothMusicModel.cardFront(s, 20_000L, 15_000L))
        // Between tracks the title may be missing for a moment: the card stays.
        assertTrue(BluetoothMusicModel.cardFront(s.copy(title = null), 1_000L, 16_000L))
        assertFalse(BluetoothMusicModel.cardFront(s.copy(phoneConnected = false, session = false), 1_000L, 16_000L))
        val paused = s.copy(playback = "paused", playingSeenAt = 10_000L)
        assertTrue(BluetoothMusicModel.playingNow(paused, 11_000L))
        assertFalse(BluetoothMusicModel.playingNow(paused, 20_000L))
        assertEquals(BluetoothMusicModel.trackKey(s), BluetoothMusicModel.trackKey(s.copy(playback = "paused")))
        assertNotEquals(BluetoothMusicModel.trackKey(s), BluetoothMusicModel.trackKey(s.copy(title = "Other")))
        assertNull(BluetoothMusicModel.trackKey(s.copy(title = " ")))
    }
}
