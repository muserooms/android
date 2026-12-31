package io.github.muserooms.music.bluetooth

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.browse.MediaBrowser
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import io.github.muserooms.music.QueueEntry

/** [MusicBinding] to the media browser service of Android's Bluetooth app. */
internal class BluetoothMusicService(
    private val context: Context, private val handler: Handler, private val events: MusicEvents,
) : MusicBinding {
    private val browser = MediaBrowser(context, SERVICE, object : MediaBrowser.ConnectionCallback() {
        override fun onConnected() = events.connected()
        override fun onConnectionSuspended() = events.suspended()
        override fun onConnectionFailed() = events.failed()
    }, null)

    override fun connect() = browser.connect()
    override fun disconnect() = browser.disconnect()
    override fun session(): MusicSession = PhoneSession(MediaController(context, browser.sessionToken), handler, events)

    override val connected: Boolean get() = browser.isConnected
    override val root: String get() = browser.root

    override fun subscribe(id: String, loaded: (List<MusicFolders.Item>) -> Unit) =
        browser.subscribe(id, object : MediaBrowser.SubscriptionCallback() {
            override fun onChildrenLoaded(parentId: String, children: MutableList<MediaBrowser.MediaItem>) =
                loaded(children.map { item ->
                    MusicFolders.Item(
                        id = item.mediaId,
                        title = item.description.title?.toString(),
                        artist = item.description.subtitle?.toString(),
                        folder = item.isBrowsable,
                        playable = item.isPlayable,
                    )
                })
        })

    override fun unsubscribe(id: String) = browser.unsubscribe(id)

    private companion object {
        val SERVICE = ComponentName(
            "com.android.bluetooth", "com.android.bluetooth.avrcpcontroller.BluetoothMediaBrowserService",
        )
    }
}

private class PhoneSession(
    private val controller: MediaController, private val handler: Handler, private val events: MusicEvents,
) : MusicSession {
    private val callback = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = events.said()
        override fun onMetadataChanged(metadata: MediaMetadata?) = events.changed()
        override fun onQueueChanged(queue: MutableList<MediaSession.QueueItem>?) = events.changed()
        override fun onQueueTitleChanged(title: CharSequence?) = events.changed()
        override fun onSessionDestroyed() = events.ended()
    }

    override val controls = object : MusicControls {
        private val buttons get() = controller.transportControls
        override fun play() = buttons.play()
        override fun pause() = buttons.pause()
        override fun next() = buttons.skipToNext()
        override fun previous() = buttons.skipToPrevious()
        override fun playQueueItem(id: Long) = buttons.skipToQueueItem(id)
        override fun playMediaId(id: String) = buttons.playFromMediaId(id, null)
    }

    override fun follow() = controller.registerCallback(callback, handler)
    override fun unfollow() = controller.unregisterCallback(callback)

    override fun read() = MusicReading(
        track = controller.metadata?.let(::PhoneTrack),
        playback = controller.playbackState?.let { ps ->
            PlaybackReport(ps.state, ps.position, ps.lastPositionUpdateTime, ps.playbackSpeed,
                ps.activeQueueItemId.takeIf { it != MediaSession.QueueItem.UNKNOWN_ID.toLong() })
        },
        queue = controller.queue.orEmpty().map { item ->
            QueueEntry(
                title = item.description.title?.toString().orEmpty(),
                artist = item.description.subtitle?.toString()?.takeIf { it.isNotBlank() },
                queueId = item.queueId,
            )
        },
        queueTitle = controller.queueTitle?.toString(),
    )
}

private class PhoneTrack(private val metadata: MediaMetadata) : MusicTrack {
    override fun text(key: String): String? = metadata.getString(key)
    override fun number(key: String): Long = metadata.getLong(key)
    override fun picture(key: String): Bitmap? = metadata.getBitmap(key)
    override val shownTitle: String? get() = metadata.description.title?.toString()
    override val icon: Bitmap? get() = metadata.description.iconBitmap
    override val iconUri: String? get() = metadata.description.iconUri?.toString()
}
