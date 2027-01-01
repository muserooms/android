package io.github.muserooms.notice

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.ask.MuseReads
import io.github.muserooms.base.SealedFile
import io.github.muserooms.base.forgetEach
import io.github.muserooms.muse.protocol.AndroidKeystoreSealer
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Takes the notices that come, now those of the set iPhone, and hands each to the three that need it: the screen
 * ([ShownNotices]), the log for Muse ([KeptNotices]) and the apps the owner chooses from ([NoticedApps]). What the owner turned
 * off is neither shown nor kept. Another source hands its own in as a [Notice] too.
 */
internal object PhoneNotices {
    const val LOG_FILE = "phone_notices.sealed"
    /** From before it was encrypted. */
    const val PLAIN_LOG_FILE = "phone_notices.json"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var context: Context? = null
    /** What Muse said and wrote in the conversation that is open now; null with none open. */
    @Volatile private var museLines: () -> List<String>? = { null }

    private val chosen = NoticedApps()
    private val kept = KeptNotices(scope)
    private val screen = ShownNotices({ museLines() }, onShown = { appIcons.load(it.app) })
    private val appIcons = AppIcons(scope, { context?.let { File(it.filesDir, AppIcons.FOLDER) } })

    val shown: StateFlow<List<Notice>> = screen.shown
    val apps: StateFlow<List<NoticedApps.App>> = chosen.apps
    val enabled: StateFlow<Boolean> = chosen.enabled
    /** Icons loaded so far, by [NoticeApp.key]. */
    val icons: StateFlow<Map<String, Bitmap>> = appIcons.loaded

    fun initialize(ctx: Context, museLines: () -> List<String>?) {
        if (context != null) return
        this.museLines = museLines
        context = ctx.applicationContext
        chosen.load(ctx.applicationContext)
        kept.load(SealedFile(File(ctx.filesDir, LOG_FILE), File(ctx.filesDir, PLAIN_LOG_FILE), AndroidKeystoreSealer("muserooms-notices")))
    }

    /**
     * A new notice; from the main thread. Its app joins the list either way; one the owner turned off (all, or its app) is
     * neither kept nor shown. While the phone rings it is kept but not shown.
     */
    fun add(n: Notice) {
        chosen.remember(n.app, n.appName)
        if (!chosen.allows(n.app)) return
        keep(NoticeLog.Entry(System.currentTimeMillis(), false, n.app.id, n.appName, n.title, n.body.ifEmpty { n.message },
            n.subtitle, n.time, n.kind, source = n.app.source))
        screen.add(n)
    }

    /** Shows a made-up one, to check the screen: it is not kept, and Muse never reads it. */
    fun sample(n: Notice) = screen.show(n)

    /** Its source cleared it, or the owner swiped it away. */
    fun remove(id: NoticeId) = screen.remove(id)

    /** [source] went away: nothing it said stays on screen. */
    fun gone(source: NoticeSource) = screen.removeAll { it.source == source }

    /** The phone started ringing (or stopped); from any thread. */
    fun setRinging(on: Boolean) = screen.setRinging(on)

    /** The conversation shows a new message: its card goes. */
    fun dropShownInConversation() = screen.dropShownInConversation()

    /** The owner's switch for every notice. */
    fun setEnabled(on: Boolean) {
        chosen.setEnabled(on)
        if (!on) screen.removeAll { true }
    }

    /** The owner's switch for one app, by its [NoticeApp.key]. */
    fun setAppOn(id: String, on: Boolean) {
        chosen.setOn(id, on)
        if (!on) screen.removeApp(id)
    }

    /** Whether the phone should be asked about new notices at all. */
    fun wanted(): Boolean = enabled.value

    /** For the log; from here for the notifications, and a call that is over from the phone. */
    fun keep(e: NoticeLog.Entry) = kept.add(e)

    /** How many are kept now. */
    fun logSize(): Int = kept.size()

    /** The calls kept on the device. */
    fun calls(): List<NoticeLog.Entry> = kept.calls()

    /** The answer to Muse's phone.notifications. */
    suspend fun listForMuse(limit: Int): JSONObject {
        MuseReadGate.pass(MuseReads.NOTICES)
        return kept.list(limit)
    }

    /** The owner's button: drops what was kept. */
    fun forgetLog() {
        kept.clear()
        scope.launch { runCatching { kept.delete() }.onFailure { Log.w("MuseRoomsNotices", "log not deleted") } }
    }

    /** A new owner: nothing of the last one's is kept, their iPhone's apps included. */
    suspend fun forgetOwner() = forgetEach({ kept.clear() }, { chosen.forget() }, { kept.delete() }, { appIcons.forget() })

    /** The icons of the apps in the list, for the settings: from the device, asked for once when missing. */
    fun loadIcons(ids: List<String>) = ids.forEach { appIcons.load(NoticeApp.of(it)) }

    /** The iPhone has shared its notifications at least once: the "turn on sharing" hint is no longer needed. */
    fun markShared() = chosen.markShared()
    fun everShared(): Boolean = chosen.everShared()
}
