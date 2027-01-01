package io.github.muserooms.notice

import android.util.Log
import io.github.muserooms.base.SealedFile
import java.io.IOException
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** The [NoticeLog] on the disk. Its messages and callers are the owner's: encrypted, as the device's storage is not. */
internal class KeptNotices(private val scope: CoroutineScope) {
    private val log = NoticeLog()
    @Volatile private var file: SealedFile? = null
    /** One writer for the file, so writes and the owner's "clear" happen in order. */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val writer = Dispatchers.IO.limitedParallelism(1)

    fun load(file: SealedFile) {
        this.file = file
        // Android Keystore can fail once and work the next time.
        val read = runCatching { file.read() }.recoverCatching { file.read() }
            .onFailure { Log.w(TAG, "log not read: ${it.javaClass.simpleName}") }
        read.getOrNull()?.let { text -> synchronized(log) { log.load(text, System.currentTimeMillis()) } }
        if (file.waiting) scope.launch { delay(READ_AGAIN_MS); save() }
    }

    fun add(e: NoticeLog.Entry) {
        synchronized(log) { log.add(e, System.currentTimeMillis()) }
        save()
    }

    fun size(): Int = synchronized(log) { log.prune(System.currentTimeMillis()); log.entries.size }

    fun calls(): List<NoticeLog.Entry> = synchronized(log) { log.prune(System.currentTimeMillis()); log.calls() }

    /** The answer to phone.notifications. */
    fun list(limit: Int): JSONObject {
        val now = System.currentTimeMillis()
        return synchronized(log) { log.prune(now); log.listJson(limit, ZoneId.systemDefault(), now) }
    }

    /** Writes the log as it is when the writer gets to it; the latest state always wins. */
    private fun save() {
        val f = file ?: return
        scope.launch(writer) {
            if (f.waiting) runCatching { f.read() }.onSuccess { if (it != null) synchronized(log) { log.addEarlier(it, System.currentTimeMillis()) } }
            // Still not: what is there stays, and the next save tries again.
            if (f.waiting) return@launch
            val json = synchronized(log) { if (log.entries.isEmpty()) null else log.toJson() }
            if (json == null) { f.delete(); return@launch }
            runCatching { f.write(json) }.onFailure { Log.w(TAG, "log not saved: ${it.javaClass.simpleName}") }
        }
    }

    /** What is kept is gone at once for everyone who asks; [delete] takes the file away too. */
    fun clear() = synchronized(log) { log.clear() }

    /** Throws when it is still on the disk. */
    suspend fun delete() {
        withContext(writer) { if (file?.delete() == false) throw IOException("the log is still there") }
        // What came meanwhile.
        save()
    }

    private companion object {
        const val TAG = "MuseRoomsNotices"
        const val READ_AGAIN_MS = 30_000L
    }
}
