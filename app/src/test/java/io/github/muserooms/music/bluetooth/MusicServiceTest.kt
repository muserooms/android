package io.github.muserooms.music.bluetooth

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.media.MediaDescription
import android.media.MediaMetadata
import android.media.browse.MediaBrowser.MediaItem
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.media.MediaBrowserService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/** Android's Bluetooth app as [BluetoothMusicService] reads it, with a made-up one in its place. */
@RunWith(RobolectricTestRunner::class)
class MusicServiceTest {
    /** A phone with one folder and one song in it. */
    class Phone : MediaBrowserService() {
        override fun onGetRoot(client: String, uid: Int, hints: Bundle?) = BrowserRoot("root", null)
        override fun onLoadChildren(parent: String, result: Result<MutableList<MediaItem>>) = result.sendResult(mutableListOf(
            MediaItem(MediaDescription.Builder().setMediaId("albums").setTitle("Albums").build(), MediaItem.FLAG_BROWSABLE),
            MediaItem(MediaDescription.Builder().setMediaId("s1").setTitle("Song").setSubtitle("Singer").build(), MediaItem.FLAG_PLAYABLE),
        ))
    }

    private val app: Application = RuntimeEnvironment.getApplication()
    private val name = ComponentName("com.android.bluetooth", "com.android.bluetooth.avrcpcontroller.BluetoothMediaBrowserService")
    private val told = mutableListOf<String>()
    private val events = object : MusicEvents {
        override fun connected() { told += "connected" }
        override fun suspended() { told += "suspended" }
        override fun failed() { told += "failed" }
        override fun said() { told += "said" }
        override fun changed() { told += "changed" }
        override fun ended() { told += "ended" }
    }
    private val music = BluetoothMusicService(app, Handler(Looper.getMainLooper()), events)

    private fun controllerOf(session: MusicSession) =
        session.javaClass.getDeclaredField("controller").apply { isAccessible = true }.get(session) as MediaController

    private fun settle() = shadowOf(Looper.getMainLooper()).idle()

    private fun connect() {
        val phone = Robolectric.buildService(Phone::class.java).create().get()
        phone.sessionToken = MediaSession(app, "phone").sessionToken
        shadowOf(app).setComponentNameAndServiceForBindService(name, phone.onBind(Intent(MediaBrowserService.SERVICE_INTERFACE)))
        music.connect()
        settle()
    }

    @Test
    fun `it connects, and reads the folders of the phone`() {
        assertFalse(music.connected)
        connect()
        assertEquals(listOf("connected"), told)
        assertTrue(music.connected)
        assertEquals("root", music.root)
        var items = emptyList<MusicFolders.Item>()
        music.subscribe("root") { items = it }
        settle()
        val (folder, song) = items
        assertEquals("albums", folder.id)
        assertTrue(folder.folder && !folder.playable)
        assertEquals("Song" to "Singer", song.title to song.artist)
        assertTrue(song.playable && !song.folder)
        music.unsubscribe("root")
        music.disconnect()
        assertFalse(music.connected)
    }

    @Test
    fun `without Android's Bluetooth it says so`() {
        shadowOf(app).declareComponentUnbindable(name)
        runCatching { music.connect() }
        settle()
        assertFalse(music.connected)
        assertFalse("connected" in told)
    }

    @Test
    fun `it reads what plays, and hears of changes until it stops to follow`() {
        connect(); told.clear()
        val session = music.session()
        // Nothing plays yet.
        assertNull(session.read().track)
        assertNull(session.read().playback)
        assertTrue(session.read().queue.isEmpty())

        val controller = shadowOf(controllerOf(session))
        controller.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, "Song").putLong(MediaMetadata.METADATA_KEY_DURATION, 180_000).build())
        controller.setPlaybackState(PlaybackState.Builder().setState(PlaybackState.STATE_PLAYING, 5_000, 1f, 77).setActiveQueueItemId(3).build())
        val now = session.read()
        assertEquals("Song", now.track!!.text(MediaMetadata.METADATA_KEY_TITLE))
        assertEquals("Song", now.track.shownTitle)
        assertEquals(180_000L, now.track.lengthMs)
        assertNull(now.track.icon)
        assertNull(now.track.iconUri)
        assertNull(now.track.picture(MediaMetadata.METADATA_KEY_ART))
        assertEquals(listOf(PlaybackState.STATE_PLAYING, 5_000L, 77L, 1f, 3L), now.playback!!.run { listOf(state, positionMs, at, speed, activeQueueId) })

        session.follow()
        controller.executeOnPlaybackStateChanged(PlaybackState.Builder().build())
        settle()
        assertEquals(listOf("said"), told)
        controller.executeOnMetadataChanged(MediaMetadata.Builder().build())
        settle()
        assertEquals(listOf("said", "changed"), told)
        controller.executeOnSessionDestroyed()
        settle()
        assertEquals(listOf("said", "changed", "ended"), told)
        session.unfollow()
        assertTrue(controller.callbacks.isEmpty())
        // The buttons go to the phone; it has none here to answer.
        session.controls.apply { play(); pause(); next(); previous(); playQueueItem(3); playMediaId("s1") }
    }
}
