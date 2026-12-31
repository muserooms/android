package io.github.muserooms.music.bluetooth

import android.util.Log
import io.github.muserooms.base.MainSteps

/**
 * Keeps the app connected to the Bluetooth app's media service, and tries again, less and less often, while it is not
 * there. Everything runs on the main thread; [session] may be read from any.
 *
 * [open] makes a new connection, or gives null before the app has started.
 */
internal class MusicConnection(
    private val later: MainSteps,
    private val folders: MusicFolders,
    private val open: (MusicEvents) -> MusicBinding?,
    private val room: Room,
) {
    /** The rest of the music, as the connection needs it. */
    interface Room {
        /** The phone said something about its playing. */
        fun said()
        /** Something about the music changed. */
        fun changed()
        /** The session is gone. */
        fun lost()
    }

    private var browser: MusicBinding? = null
    /** The phone's player, while connected. */
    @Volatile var session: MusicSession? = null
        private set
    private var retryMs = RETRY_MIN_MS
    private var loggedFailure = false
    private val retry = Runnable { connect() }

    private val events = object : MusicEvents {
        override fun connected() {
            val b = browser ?: return
            val s = try {
                b.session()
            } catch (e: RuntimeException) {
                Log.w(TAG, "no session from the Bluetooth media service: ${e.javaClass.simpleName}")
                drop(); retryLater(); return
            }
            session = s
            s.follow()
            retryMs = RETRY_MIN_MS
            loggedFailure = false
            Log.i(TAG, "connected to the Bluetooth media service")
            room.changed()
            folders.read(browser)
        }

        override fun suspended() {
            Log.i(TAG, "the Bluetooth media service went away")
            drop(); retryLater()
        }

        override fun failed() {
            if (!loggedFailure) Log.w(TAG, "cannot connect to the Bluetooth media service; retrying")
            loggedFailure = true
            drop(); retryLater()
        }

        override fun said() = room.said()
        override fun changed() = room.changed()

        override fun ended() {
            Log.i(TAG, "the Bluetooth media session ended")
            drop(); retryLater()
        }
    }

    fun connect() {
        if (browser != null) return
        val b = open(events) ?: return
        browser = b
        try {
            b.connect()
        } catch (e: RuntimeException) {
            Log.w(TAG, "cannot bind the Bluetooth media service: ${e.javaClass.simpleName}")
            drop(); retryLater()
        }
    }

    /** Bluetooth or a phone just came up: try now rather than at the next backoff step. */
    fun reconnectNow() {
        retryMs = RETRY_MIN_MS
        if (browser == null) {
            later.cancel(retry)
            connect()
        } else if (session != null) {
            readFolders()
        }
    }

    /** Other phones, other folders. */
    fun readFolders() = folders.read(browser, fresh = true)

    private fun retryLater() {
        later.cancel(retry)
        later.after(retryMs, retry)
        retryMs = (retryMs * 2).coerceAtMost(RETRY_MAX_MS)
    }

    private fun drop() {
        session?.unfollow()
        session = null
        browser?.let { b -> runCatching { b.disconnect() } }
        browser = null
        folders.forget()
        room.lost()
    }

    private companion object {
        const val TAG = "MuseRoomsBtMusic"
        const val RETRY_MIN_MS = 2_000L
        const val RETRY_MAX_MS = 60_000L
    }
}
