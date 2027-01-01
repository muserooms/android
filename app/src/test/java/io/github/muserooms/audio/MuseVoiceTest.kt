package io.github.muserooms.audio

import android.media.MediaPlayer
import android.os.Looper
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowMediaPlayer

/** Muse's recorded messages: one at a time, never longer than allowed, and silent once stopped. */
@RunWith(RobolectricTestRunner::class)
class MuseVoiceTest {
    private val scope = CoroutineScope(Dispatchers.Main)
    private val players = mutableListOf<MediaPlayer>()
    private val lengths = mutableListOf<Result<Int>>()
    private val voice = MuseVoice(CallVolume({ null }))
    private var ends = 0
    private var preparesMs = 0

    @Before
    fun clips() {
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(4_000, preparesMs) }
        ShadowMediaPlayer.setCreateListener { player, _ -> players += player }
    }

    @After
    fun done() {
        voice.stop()
        pass(0)
        scope.cancel()
        ShadowMediaPlayer.resetStaticState()
    }

    private fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(ms, TimeUnit.MILLISECONDS)

    private fun play(limitMs: Int = 30_000) {
        scope.launch { lengths += runCatching { voice.play(ByteArray(8), limitMs) { ends++ } } }
        pass(1)
    }

    private fun sounds(n: Int) = shadowOf(players[n]).state == ShadowMediaPlayer.State.STARTED

    @Test
    fun `a message plays to its end and says so once`() {
        play()
        assertEquals(listOf(Result.success(4_000)), lengths)
        assertTrue(voice.playing)
        assertTrue(sounds(0))
        pass(5_000)
        assertFalse(voice.playing)
        assertEquals(1, ends)
        // The limit passes later and ends nothing more.
        pass(60_000)
        assertEquals(1, ends)
    }

    @Test
    fun `one that is too long is cut off`() {
        play(limitMs = 1_000)
        pass(900)
        assertTrue(voice.playing)
        pass(200)
        assertFalse(voice.playing)
        assertEquals(ShadowMediaPlayer.State.END, shadowOf(players[0]).state)
        assertEquals(1, ends)
    }

    /** Whoever stopped it goes on by itself. */
    @Test
    fun `stopped, it is silent at once and tells of no end`() {
        play()
        voice.stop()
        assertFalse(voice.playing)
        pass(60_000)
        assertEquals(ShadowMediaPlayer.State.END, shadowOf(players[0]).state)
        assertEquals(0, ends)
    }

    @Test
    fun `stopped while it prepares, it never sounds`() {
        preparesMs = 500
        play()
        assertFalse(voice.playing)
        voice.stop()
        pass(1_000)
        assertEquals(listOf(Result.success(0)), lengths)
        assertFalse(voice.playing)
        assertEquals(0, ends)
    }

    @Test
    fun `the next message takes the place of the one before`() {
        play()
        play()
        assertEquals(2, players.size)
        assertFalse(sounds(0))
        assertTrue(sounds(1))
        pass(5_000)
        assertEquals("only the second came to its end", 1, ends)
    }

    @Test
    fun `what is no sound is refused and leaves nothing behind`() {
        preparesMs = 500
        play()
        shadowOf(players[0]).invokeErrorListener(MediaPlayer.MEDIA_ERROR_UNKNOWN, 0)
        pass(1)
        assertTrue(lengths.single().exceptionOrNull() is IOException)
        assertFalse(voice.playing)
        assertEquals(ShadowMediaPlayer.State.END, shadowOf(players[0]).state)
    }
}
