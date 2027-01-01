package io.github.muserooms.update

import android.content.Context
import android.util.Log
import io.github.muserooms.BuildConfig
import io.github.muserooms.base.throwIfStopped
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.muse.protocol.sendChat
import io.github.muserooms.notice.scheduled.NoticeControls
import io.github.muserooms.talk.chat.ChatFailure
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * After the app was updated, tells Muse once (per version and pairing) in the device's own chat
 * to read the room's guides again: what the room can do may have changed. Not after a first install.
 */
internal class UpdateNews(private val scope: CoroutineScope, private val notices: NoticeControls, private val context: () -> Context?) {
    private val telling = AtomicBoolean(false)

    fun tell(session: LinkSession, ownerKey: String) {
        val ctx = context() ?: return
        val now = BuildConfig.VERSION_NAME
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val key = "told_" + ownerKey.hashCode()
        val before = prefs.getString(key, null)
        if (before == now) return
        val updated = runCatching {
            ctx.packageManager.getPackageInfo(ctx.packageName, 0).let { it.lastUpdateTime > it.firstInstallTime }
        }.getOrDefault(false)
        if (before == null && !updated) { prefs.edit().putString(key, now).apply(); return }
        if (!telling.compareAndSet(false, true)) return
        scope.launch {
            try {
                session.sendChat(message(before, now), sessionId = notices.chat())
                // Only now: a message that did not go out is sent at the next connection.
                prefs.edit().putString(key, now).apply()
                Log.i(TAG, "Told Muse about the update to $now")
            } catch (e: Exception) {
                e.throwIfStopped()
                Log.w(TAG, "Update message not sent: ${e.javaClass.simpleName}")
                // A lost link says nothing about the chat: it stays the one the notices use.
                if (ChatFailure.chatInDoubt(e)) notices.resetChat()
            } finally {
                telling.set(false)
            }
        }
    }

    companion object {
        private const val TAG = "MuseRooms"
        private const val PREFS = "muserooms_update"

        fun message(before: String?, now: String): String =
            "[MuseRooms update] This Echo Show now runs MuseRooms v$now" + (before?.let { " (was v$it)" } ?: "") + ". " +
                "See what changed with muserooms.history" + (before?.let { " (since: $it)" } ?: "") + ". " +
                "Read each guide again with muserooms.guide, and answer about the room's features from them, not from memory. " +
                "This is an automatic message from the Echo Show; no reply in this chat is needed."
    }
}
