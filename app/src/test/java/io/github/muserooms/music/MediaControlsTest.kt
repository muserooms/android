package io.github.muserooms.music

import android.app.Application
import android.app.NotificationManager
import android.content.ComponentName
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import io.github.muserooms.assertRefused
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.service.MediaAccessService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** The media commands without a phone: they go to the player app that is active on this device. */
@RunWith(RobolectricTestRunner::class)
class MediaControlsTest {
    private val app: Application = RuntimeEnvironment.getApplication()

    @Test
    fun `it needs the owner's access to the notifications`() {
        assertFalse(MediaControls.hasAccess(app))
        shadowOf(app.getSystemService(NotificationManager::class.java))
            .setNotificationListenerAccessGranted(ComponentName(app, MediaAccessService::class.java), true)
        assertTrue(MediaControls.hasAccess(app))
    }

    @Test
    fun `without a player Muse is told so`() {
        assertRefused("no_active_media_session") { MediaControls.execute(app, PlayerFade(CallVolume({ app })), MediaCommand.PLAY) }
    }

    /** What the player does with it is the player's; that it can be pressed at all is seen here. */
    @Test
    fun `the buttons it allows are pressed, and a list it does not share is not made up`() {
        val controller = MediaSession(app, "player").controller
        val can = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_SEEK_TO
        shadowOf(controller).run {
            setPackageName("org.example.player")
            setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_PAUSED, 0, 0f).setActions(can).build())
        }
        shadowOf(app.getSystemService(MediaSessionManager::class.java)).addController(controller)
        for (command in listOf(MediaCommand.PLAY, MediaCommand.NEXT, MediaCommand.PREVIOUS, MediaCommand.RESTART))
            assertEquals(command.wire, "sent", MediaControls.execute(app, PlayerFade(CallVolume({ app })), command).getString("result"))
        assertFalse(MediaControls.execute(app, PlayerFade(CallVolume({ app })), MediaCommand.QUEUE).getBoolean("available"))
    }

    @Test
    fun `it tells what the active player plays`() {
        val controller = MediaSession(app, "player").controller
        shadowOf(controller).run {
            setPackageName("org.example.player")
            setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, 0, 1f).build())
            setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, "First Snow")
                .putString(MediaMetadata.METADATA_KEY_ARTIST, "Sample Artist").build())
        }
        shadowOf(app.getSystemService(MediaSessionManager::class.java)).addController(controller)
        val told = MediaControls.execute(app, PlayerFade(CallVolume({ app })), MediaCommand.NOW_PLAYING)
        assertEquals(listOf("org.example.player", "playing", "First Snow", "Sample Artist"),
            listOf("package", "state", "title", "artist").map(told::getString))
        assertRefused("unsupported") { MediaControls.execute(app, PlayerFade(CallVolume({ app })), MediaCommand.NEXT) }
    }
}
