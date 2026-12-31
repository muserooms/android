package io.github.muserooms.command

import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.notice.NoticeControls
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.phone.CallSummary
import io.github.muserooms.phone.OwnerPhone
import io.github.muserooms.phone.PhoneCommands
import io.github.muserooms.phone.RecordingCommands
import io.github.muserooms.room.BrowserControls
import io.github.muserooms.room.LightCommands
import io.github.muserooms.room.RoomControls
import io.github.muserooms.room.Sensors
import io.github.muserooms.room.SpaceControls
import io.github.muserooms.room.WidgetControls
import io.github.muserooms.service.MuseRoomsRuntime
import io.github.muserooms.talk.QuickActions
import io.github.muserooms.wake.VoiceRecorder
import io.github.muserooms.wake.WakeWordCommands
import io.github.muserooms.wake.WakeWordSetup
import io.github.muserooms.wake.WakeWords
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/**
 * One thing the room can do for Muse, with all that belongs to it: what it loads, its commands, its guide and what it
 * forgets. The rest of the app goes through [Features.all] only, so a new feature is one entry there.
 */
internal interface Feature {
    /** The topic of muserooms.guide that explains it, or null when the commands say enough. */
    val topic: String? get() = null
    fun guide(): String = ""
    /** Reads what the feature keeps on the device; when the app starts. */
    fun load(context: Context) = Unit
    fun commands(scope: FeatureScope): List<Command>
    /** The owner is gone: deletes what was theirs. It has no default, so that nobody forgets it: say so when there is nothing. It is called again when it throws. */
    suspend fun forgetOwner(context: Context)
}

/** Does every step, also when one before it fails; then throws the first failure. */
internal suspend fun forgetEach(vararg steps: suspend () -> Unit) {
    var failed: Exception? = null
    for (step in steps) {
        try {
            step()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (failed == null) failed = e
        }
    }
    failed?.let { throw it }
}

/** What the commands of one connection to Muse need from the app. */
internal class FeatureScope(
    val session: LinkSession,
    /** Throws unless the pairing the commands were registered for still holds. */
    val checkPaired: () -> Unit,
    val context: () -> Context?,
)

internal object Features {
    /** In the order Muse gets the commands. */
    val all: List<Feature> = listOf(
        SceneFeature, WidgetFeature, NoticeFeature, BrowserFeature, QuickActionFeature, PhoneFeature, LightFeature, WakeWordFeature,
    )

    val topics: List<String> get() = all.mapNotNull { it.topic }

    fun guide(topic: String): String? = all.find { it.topic == topic }?.guide()
}

private object SceneFeature : Feature {
    override val topic = "scene"
    override fun guide() = RoomControls.GUIDE
    override fun load(context: Context) = RoomControls.load(context)
    override fun commands(scope: FeatureScope) = RoomControls.commands(scope.session, guard = scope.checkPaired)
    // The store has wiped the files: loading again empties what is shown.
    override suspend fun forgetOwner(context: Context) = RoomControls.load(context)
}

private object WidgetFeature : Feature {
    override val topic = "widgets"
    override fun guide() = WidgetControls.guide()
    override fun load(context: Context) = WidgetControls.load(context)
    override fun commands(scope: FeatureScope) =
        WidgetControls.commands(scope.session, ran = MuseRoomsRuntime::museRanQuick, guard = scope.checkPaired)
    override suspend fun forgetOwner(context: Context) = forgetEach({ WidgetControls.load(context) }, { WidgetControls.hideShown() })
}

private object NoticeFeature : Feature {
    override val topic = "notices"
    override fun guide() = NoticeControls.GUIDE
    override fun load(context: Context) = NoticeControls.load(context)
    override fun commands(scope: FeatureScope) = NoticeControls.commands(guard = scope.checkPaired)
    override suspend fun forgetOwner(context: Context) = NoticeControls.load(context)
}

private object BrowserFeature : Feature {
    override val topic = "browser"
    override fun guide() = SpaceControls.GUIDE + BrowserControls.GUIDE
    override fun commands(scope: FeatureScope) = SpaceControls.commands(scope.checkPaired) + BrowserControls.commands(scope.checkPaired)
    /** The muse.ai panel's sign-in belongs to the owner too. CookieManager wants the main thread. */
    override suspend fun forgetOwner(context: Context) = withContext(Dispatchers.Main) {
        WebStorage.getInstance().deleteAllData()
        val cookies = CookieManager.getInstance()
        withTimeout(COOKIES_MS) { suspendCancellableCoroutine { done -> cookies.removeAllCookies { if (done.isActive) done.resume(Unit) } } }
        withContext(Dispatchers.IO) { cookies.flush() }
    }

    private const val COOKIES_MS = 10_000L
}

private object QuickActionFeature : Feature {
    override fun load(context: Context) = QuickActions.load(context)
    override fun commands(scope: FeatureScope) = QuickActions.commands(scope.checkPaired)
    override suspend fun forgetOwner(context: Context) = QuickActions.forget()
}

/** The phone itself is [OwnerPhone]; here is what Muse may ask of it. */
private object PhoneFeature : Feature {
    override val topic = "phone"
    override fun guide() = PhoneCommands.GUIDE
    override fun commands(scope: FeatureScope) =
        PhoneCommands.commands(scope.checkPaired, scope.context, MuseRoomsRuntime.askedPhone) { MuseRoomsRuntime.sendRecording(scope.session, it) } +
            RecordingCommands.commands(scope.checkPaired, scope.context, MuseRoomsRuntime.askedPhone)
    override suspend fun forgetOwner(context: Context) = forgetEach(
        { PhoneNotices.forgetOwner() },
        // A call being recorded now: the tape stops here, and what it has is kept, for a day like any other.
        { MuseRoomsRuntime.echoPhone?.recording = false },
        { CallSummary.recordings(context).clear() },
        { MuseRoomsRuntime.setRecordCalls(false) },
    )
}

/** Its log also holds whether the owner was near. */
private object LightFeature : Feature {
    override fun commands(scope: FeatureScope) = LightCommands.commands(scope.checkPaired)
    override suspend fun forgetOwner(context: Context) = Sensors.forget()
}

private object WakeWordFeature : Feature {
    override val topic = "wakeword"
    override fun guide() = WakeWordCommands.GUIDE
    override fun commands(scope: FeatureScope) = WakeWordCommands.commands(scope.checkPaired, scope.context, MuseRoomsRuntime.wakeWordRoom) { path ->
        val dir = scope.context()?.cacheDir ?: throw CommandFailure("unavailable", "The device is not ready yet. Try again shortly.")
        RoomControls.fetch(scope.session, path, WakeWords.MOST_BYTES, dir)
    }
    override suspend fun forgetOwner(context: Context) = forgetEach(
        { VoiceRecorder.enrollment.end() }, { WakeWordSetup.forget(context) }, { MuseRoomsRuntime.deleteOwnWakeWord() },
    )
}
