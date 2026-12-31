package io.github.muserooms.music.bluetooth

import android.media.MediaMetadata
import android.media.session.PlaybackState
import io.github.muserooms.base.PreviewSamples
import io.github.muserooms.music.FakeTrack
import io.github.muserooms.music.MusicModel
import io.github.muserooms.music.MusicRig
import io.github.muserooms.music.picture
import io.github.muserooms.music.song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the screen shows of the phone's music, as the phone tells it, late or not at all. */
class PhoneMusicTest {
    private val rig = MusicRig()
    private val device = rig.device
    private val music = rig.music

    /** It has played for a second, from [at]: what is asked for now is newer than the phone's word. */
    private fun playsSong(at: Long = 10_000L) { device.streaming = true; device.names(song("Song")); device.plays(at); rig.pass(1_000) }

    // ---- Stopping ----

    @Test fun musicStoppedHereIsOverAtOnceWhileItStillFades() {
        device.fadeMs = 1_500
        playsSong()
        music.orders.togglePlay()
        assertTrue(music.orders.stopping.value)
        assertEquals(emptyList<String>(), device.player.pressed)
        rig.pass(1_500)
        assertEquals(listOf("pause"), device.player.pressed)
        // The iPhone has not said it yet.
        assertEquals("paused", rig.state.playback)
        device.pauses(12_000)
        assertEquals("paused", rig.state.playback)
        assertTrue(music.orders.stopping.value)
    }

    /** The room rides out a stop only while this is no stop from here ([io.github.muserooms.ui.standby.MusicFront.playsInRoom]). */
    @Test fun aShortStopForANotificationsSoundIsNoStopFromHere() {
        playsSong()
        device.pauses(15_000)
        assertEquals("paused", rig.state.playback)
        assertFalse(music.orders.stopping.value)
        rig.pass(2_000)
        device.plays(15_000)
        assertEquals("playing", rig.state.playback)
        assertFalse(music.orders.stopping.value)
    }

    @Test fun aStopThePhoneIgnoresIsTakenBackAfterTwelveSeconds() {
        playsSong()
        music.orders.togglePlay()
        rig.pass(11_999)
        assertEquals("paused", rig.state.playback)
        rig.pass(1)
        assertEquals("playing", rig.state.playback)
        assertFalse(music.orders.stopping.value)
    }

    @Test fun playingAgainFromThePhoneEndsTheStop() {
        playsSong()
        music.orders.togglePlay()
        rig.pass()
        rig.pass(3_000)
        device.pauses(13_000)
        rig.pass(60_000)
        device.plays(13_000)
        assertEquals("playing", rig.state.playback)
        assertFalse(music.orders.stopping.value)
    }

    @Test fun playDuringTheFadeKeepsTheMusic() {
        device.fadeMs = 1_500
        playsSong()
        music.orders.togglePlay()
        rig.pass(500)
        music.orders.togglePlay()
        rig.pass(5_000)
        assertEquals(listOf("play"), device.player.pressed)
        assertFalse(music.orders.stopping.value)
    }

    @Test fun silenceTurnsAnOldPlayingIntoPaused() {
        playsSong()
        rig.pass(10_000)
        device.streaming = false
        music.publish()
        assertEquals("playing", rig.state.playback)
        // Nothing else happens: it looks again by itself.
        rig.pass(MusicStream.SURE_MS + 50)
        assertEquals("paused", rig.state.playback)
    }

    // ---- The track ----

    @Test fun aMissingTitleIsTakenFromWhatAndroidShows() {
        device.plays()
        device.names(FakeTrack(mapOf(MediaMetadata.METADATA_KEY_TITLE to " ", MediaMetadata.METADATA_KEY_DISPLAY_TITLE to "Podcast")))
        assertEquals("Podcast", rig.state.title)
        device.names(FakeTrack(shownTitle = "Radio"))
        assertEquals("Radio", rig.state.title)
        assertNull(rig.state.artist)
        assertNull(rig.state.durationMs)
    }

    @Test fun withoutAnyTitleThereIsNoCard() {
        device.plays()
        for (track in listOf(null, FakeTrack(shownTitle = ""))) {
            device.names(track)
            assertTrue(rig.state.active)
            assertFalse(MusicModel.cardVisible(rig.state, rig.steps.now))
        }
    }

    @Test fun theArtistIsTheTracksThenTheAlbums() {
        val album = mapOf(MediaMetadata.METADATA_KEY_ALBUM_ARTIST to "Various", MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE to "Hits")
        device.names(FakeTrack(album + (MediaMetadata.METADATA_KEY_ARTIST to "Singer")))
        assertEquals("Singer", rig.state.artist)
        device.names(FakeTrack(album))
        assertEquals("Various", rig.state.artist)
    }

    @Test fun theNextTracksLateNameReplacesTheLast() {
        playsSong(190_000)
        rig.pass(9_000)
        device.plays(0)
        assertEquals("Song", rig.state.title)
        rig.pass(700)
        device.names(song("Next", "Other", length = 90_000L))
        assertEquals("Next", rig.state.title)
        assertEquals("Other", rig.state.artist)
        assertEquals(90_000L, rig.state.durationMs)
        assertEquals(700L, rig.position)
    }

    // ---- Cover art ----

    @Test fun theLastCoverGoesAtOnceAndTheNewOneComesWhenRead() {
        playsSong()
        val first = picture()
        device.names(song("Song", art = "content://art/1"))
        device.covers.single().second(first)
        assertSame(first, music.art.value)
        assertTrue(rig.state.hasArt)
        device.names(song("Next", art = "content://art/2"))
        assertNull(music.art.value)
        assertFalse(rig.state.hasArt)
        val second = picture()
        device.covers.last().second(second)
        assertSame(second, music.art.value)
    }

    @Test fun aCoverReadTooLateIsNotShownOnTheNextTrack() {
        playsSong()
        device.names(song("Song", art = "content://art/1"))
        device.names(song("Next"))
        device.covers.single().second(picture())
        assertNull(music.art.value)
        assertFalse(rig.state.hasArt)
    }

    @Test fun aCoverIsReadOnceHoweverOftenThePhoneSpeaks() {
        device.names(song("Song", art = "content://art/1"))
        device.plays(1_000)
        device.pauses(2_000)
        assertEquals(listOf("content://art/1"), device.covers.map { it.first })
    }

    @Test fun aCoverThatCouldNotBeReadIsTriedAFewTimes() {
        device.names(song("Song", art = "content://art/1"))
        device.covers.last().second(null)
        device.plays(1_000)
        assertEquals(2, device.covers.size)
        val late = picture()
        device.covers.last().second(late)
        assertSame(late, music.art.value)
        device.names(song("Next", art = "content://art/2"))
        for (i in 1..6) { device.covers.last().second(null); device.plays(i * 1_000L) }
        assertEquals("not for ever", 2 + MusicArt.MOST_TRIES, device.covers.size)
    }

    @Test fun aPhoneThatLeftLeavesNoCover() {
        device.names(FakeTrack(pictures = mapOf(MediaMetadata.METADATA_KEY_ART to picture())))
        assertNotNull(music.art.value)
        device.connectedPhone = AudioPhone(false)
        device.events.changed()
        assertNull(music.art.value)
    }

    @Test fun coversAreReadNoSmallerThanTheCardNeeds() {
        assertEquals(1, MusicArt.shrinkBy(799, 799))
        assertEquals(2, MusicArt.shrinkBy(800, 800))
        assertEquals(4, MusicArt.shrinkBy(3_000, 1_600))
        // Not a picture.
        assertEquals(1, MusicArt.shrinkBy(-1, -1))
    }

    // ---- The position ----

    @Test fun thePositionMovesWhilePlayingAndStandsWhilePaused() {
        playsSong(10_000)
        rig.pass(4_000)
        assertEquals(15_000L, rig.position)
        device.pauses(15_200)
        rig.pass(30_000)
        assertEquals(15_200L, rig.position)
    }

    @Test fun afterAStopThePhoneHasNotConfirmedThePositionIsUnknown() {
        playsSong(10_000)
        music.orders.togglePlay()
        rig.pass()
        assertNull(rig.position)
        device.pauses(12_000)
        assertEquals(12_000L, rig.position)
    }

    @Test fun aPositionFarPastTheEndIsNotShown() {
        device.names(song("Song", length = 200_000L))
        device.plays(205_000)
        assertEquals(200_000L, rig.position)
        device.plays(206_000)
        assertNull(rig.position)
    }

    @Test fun aPhoneWithoutAPositionHasNone() {
        device.names(song("Song"))
        device.plays(-1)
        assertNull(rig.position)
        device.says(PlaybackState.STATE_NONE, 5_000)
        assertNull(rig.position)
    }

    // ---- An old word, and the connection made anew ----

    /** The phone went quiet at "playing" long ago, and no sound comes. */
    private fun stuck() { playsSong(); rig.pass(10_000); device.streaming = false; music.publish(); rig.pass(MusicStream.SURE_MS + 50) }

    @Test fun aPhoneStuckAtPlayingIsConnectedAnewAfterThreeSeconds() {
        stuck()
        rig.pass(2_999)
        assertEquals(0, device.renewed)
        rig.pass(1)
        assertEquals(1, device.renewed)
    }

    @Test fun itsNewWordComesInTime() {
        stuck()
        rig.pass(1_000)
        device.pauses(20_000)
        rig.pass(60_000)
        assertEquals(0, device.renewed)
    }

    @Test fun thePhoneIsNotConnectedAnewDuringACall() {
        stuck()
        device.onPhone = true
        rig.pass(60_000)
        assertEquals(0, device.renewed)
        device.onPhone = false
        rig.pass(3_000)
        assertEquals(1, device.renewed)
    }

    @Test fun norWhileItsMusicSoundsAgainOrTooSoonAfterTheLastTime() {
        stuck()
        device.streaming = true
        rig.pass(3_000)
        assertEquals(0, device.renewed)
        val other = MusicRig()
        other.device.ready = false
        other.device.names(song("Song")); other.device.plays(0)
        other.pass(10_000)
        other.device.streaming = false
        other.music.publish()
        other.pass(60_000)
        assertEquals("paused", other.state.playback)
        assertEquals(0, other.device.renewed)
    }

    // ---- The preview ----

    @Test fun thePhoneDoesNotBreakIntoThePreviewAndIsBackAfterIt() {
        playsSong()
        device.names(song("Song", art = "content://art/1"))
        music.previewForUi(PreviewSamples.of(java.util.Locale.ENGLISH))
        assertEquals("Morning Light", rig.state.title)
        val sample = music.art.value
        device.covers.last().second(picture())
        assertSame("the sample keeps its cover", sample, music.art.value)
        device.names(song("Next"))
        assertEquals("Morning Light", rig.state.title)
        music.previewForUi(null)
        assertEquals("Next", rig.state.title)
        assertFalse(rig.state.hasArt)
        assertNull(music.art.value)
    }
}
