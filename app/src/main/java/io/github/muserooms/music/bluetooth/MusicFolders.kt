package io.github.muserooms.music.bluetooth

import android.util.Log
import io.github.muserooms.music.MusicModel
import io.github.muserooms.music.QueueEntry

/**
 * The phone's now-playing folder in the browse tree, for phones whose session has no queue. The root lists one folder
 * per connected phone (or the players and the now-playing folder directly); only those and the now-playing folders
 * under them are opened, so the phone's library is not walked. Used on the main thread.
 */
internal class MusicFolders(private val onChange: () -> Unit) {
    /** The browse tree of one connection. */
    interface Tree {
        val connected: Boolean
        val root: String
        /** Has [loaded] told what is in the folder [id], now and when it changes. */
        fun subscribe(id: String, loaded: (List<Item>) -> Unit)
        fun unsubscribe(id: String)
    }

    /** An entry of a folder; it can be a [folder] itself. */
    class Item(val id: String?, val title: String?, val artist: String?, val folder: Boolean, val playable: Boolean)

    private enum class Folder { ROOT, PHONE, NOW_PLAYING }

    /** The now-playing folder's items. */
    var queue: List<QueueEntry> = emptyList()
        private set
    private val subscribed = mutableSetOf<String>()
    /** The connection read last; what an older one still sends does not count. */
    private var tree: Tree? = null

    /** Opens the folders of [tree], or with [fresh] all of them anew. */
    fun read(tree: Tree?, fresh: Boolean = false) {
        this.tree = tree
        if (fresh) {
            tree?.let { t -> for (id in subscribed) runCatching { t.unsubscribe(id) } }
            subscribed.clear()
            queue = emptyList()
        }
        val t = tree?.takeIf { it.connected } ?: return
        subscribe(t, t.root, Folder.ROOT)
    }

    /** The connection is gone, and its folders with it. */
    fun forget() {
        tree = null
        subscribed.clear()
        queue = emptyList()
    }

    private fun subscribe(t: Tree, id: String, kind: Folder) {
        if (!subscribed.add(id)) return
        try {
            t.subscribe(id) { items -> if (tree === t) loaded(t, kind, items) }
        } catch (e: RuntimeException) {
            Log.w(TAG, "cannot browse a Bluetooth folder: ${e.javaClass.simpleName}")
        }
    }

    private fun loaded(t: Tree, kind: Folder, items: List<Item>) {
        if (kind == Folder.NOW_PLAYING) {
            queue = items.filter { it.playable }.map { item ->
                QueueEntry(title = item.title.orEmpty(), artist = item.artist?.takeIf { it.isNotBlank() }, mediaId = item.id)
            }
            onChange()
            return
        }
        for (item in items) {
            if (!item.folder) continue
            val id = item.id ?: continue
            when {
                MusicModel.isNowPlayingFolder(id, item.title) -> subscribe(t, id, Folder.NOW_PLAYING)
                // Under the root: one folder per phone. Below that, only now playing is opened.
                kind == Folder.ROOT -> subscribe(t, id, Folder.PHONE)
            }
        }
    }

    private companion object {
        const val TAG = "MuseRoomsBtMusic"
    }
}
