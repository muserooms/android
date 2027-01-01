package io.github.muserooms.talk.pictures

import android.util.Log
import io.github.muserooms.base.throwIfStopped
import io.github.muserooms.files.VmFiles
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.state.ChatMedia
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The pictures of the last conversation, fetched from Muse's VM. They go when new ones come in another conversation, and with their owner. */
internal class ChatPictures(private val pause: suspend (Long) -> Unit = ::delay) {
    /** Which there are, and which has the whole screen. */
    val full = FullPictures()

    private val _files = MutableStateFlow<Map<String, File?>>(emptyMap())
    /** The ones that have come, by id; null for one that cannot be had. */
    val files: StateFlow<Map<String, File?>> = _files.asStateFlow()

    private var dir: File? = null
    /** One after the other: they are large, and the device is small. */
    private val one = Mutex()
    private var count = 0

    /** The app starts, or its owner is gone: nothing is left of before. */
    fun load(folder: File) {
        dir = folder
        clear()
    }

    /** A new conversation has none yet: the last ones can still be asked for until it has. */
    fun begin() {
        full.close()
        old = true
    }

    @Volatile private var old = false

    fun clear() {
        old = false
        full.have(emptyList())
        _files.value = emptyMap()
        dir?.listFiles()?.forEach { it.delete() }
    }

    /** [media] came in the conversation: they have their place, and wait for [fetch]. */
    fun expect(media: List<ChatMedia>) {
        if (old) clear()
        full.have((full.look.value.all + media).distinctBy { it.id })
    }

    /** Gets the files of [media] from Muse's VM. */
    suspend fun fetch(media: List<ChatMedia>, vm: VmFiles.Vm) {
        for (m in media) one.withLock {
            if (_files.value[m.id] != null) return@withLock
            val file = fetch(m, vm)
            if (wanted(m)) _files.update { it + (m.id to file) } else file?.delete()
        }
    }

    /** The file of [media] once it has come, or null when it cannot be had. */
    suspend fun file(media: ChatMedia): File? = files.first { media.id in it || !wanted(media) }[media.id]

    private fun wanted(m: ChatMedia) = full.look.value.all.any { it.id == m.id }

    private suspend fun fetch(m: ChatMedia, vm: VmFiles.Vm): File? {
        val folder = dir?.also { it.mkdirs() } ?: return null
        val max = if (m.kind == ChatMedia.Kind.VIDEO) MAX_VIDEO else MAX_IMAGE
        repeat(TRIES) { tried ->
            if (!wanted(m)) return null
            try {
                val got = VmFiles.fetch(vm, m.source, max, folder, "part").file
                val place = File(folder, "${++count}")
                return if (got.renameTo(place)) place else null.also { got.delete() }
            } catch (e: Exception) {
                e.throwIfStopped()
                Log.w(TAG, "a picture of the chat did not come: ${(e as? CommandFailure)?.code ?: e.javaClass.simpleName}")
                // Muse may be saving a widget, or the link has just gone.
                if (tried < TRIES - 1) pause(AGAIN_MS)
            }
        }
        return null
    }

    companion object {
        /** In the app's own files, for the time of a conversation. */
        const val FOLDER = "chat-pictures"
        private const val TAG = "MuseRoomsChat"
        private const val MAX_IMAGE = 12 * 1024 * 1024
        private const val MAX_VIDEO = 40 * 1024 * 1024
        private const val TRIES = 5
        private const val AGAIN_MS = 3_000L
    }
}

/** Those of the running app. */
internal val conversationPictures = ChatPictures()
