package io.github.muserooms.command

import android.content.Context
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.base.QuickStep
import io.github.muserooms.base.forgetEach
import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.notice.AppIcons
import io.github.muserooms.notice.NoticeCommands
import io.github.muserooms.notice.NoticeControls
import io.github.muserooms.notice.NoticeGuide
import io.github.muserooms.notice.PhoneNotices
import io.github.muserooms.phone.OwnerPhone
import io.github.muserooms.phone.PhoneCommands
import io.github.muserooms.phone.PhoneGuide
import io.github.muserooms.phone.RecordingCommands
import io.github.muserooms.phone.recording.CallSummary
import io.github.muserooms.room.BrowserCommands
import io.github.muserooms.room.BrowserControls
import io.github.muserooms.room.BrowserGuide
import io.github.muserooms.room.LightCommands
import io.github.muserooms.room.RoomControls
import io.github.muserooms.room.RoomGuide
import io.github.muserooms.room.Sensors
import io.github.muserooms.room.SpaceControls
import io.github.muserooms.room.VmFiles
import io.github.muserooms.room.WidgetControls
import io.github.muserooms.room.WidgetGuide
import io.github.muserooms.talk.pictures.ChatPictures
import io.github.muserooms.talk.pictures.PictureCommands
import io.github.muserooms.talk.pictures.conversationPictures
import io.github.muserooms.talk.quick.QuickActions
import io.github.muserooms.talk.quick.QuickCommands
import io.github.muserooms.wake.VoiceRecorder
import io.github.muserooms.wake.WakeWordCommands
import io.github.muserooms.wake.WakeWordSetup
import io.github.muserooms.wake.WakeWords
import java.io.File
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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
    /** Those of its commands that work in quick actions. */
    val quickSteps: List<QuickStep> get() = emptyList()
    /** What it keeps of the owner under [filesDir]: the store deletes it with the pairing, before [forgetOwner]. Settings of the device are not the owner's. */
    fun ownerFiles(filesDir: File): List<File> = emptyList()
    /** The owner is gone: deletes what was theirs. It has no default, so that nobody forgets it: say so when there is nothing. It is called again when it throws. */
    suspend fun forgetOwner(context: Context, home: FeatureHome)
}

/** What the commands of one connection to Muse need from the app. */
internal class FeatureScope(
    val session: LinkSession,
    /** Throws unless the pairing the commands were registered for still holds. */
    val checkPaired: () -> Unit,
    val context: () -> Context?,
    val home: FeatureHome,
)

internal object Features {
    /** In the order Muse gets the commands. */
    val all: List<Feature> = listOf(
        AllowedFeature, PictureFeature, SceneFeature, WidgetFeature, NoticeFeature, BrowserFeature, QuickActionFeature, PhoneFeature, LightFeature, WakeWordFeature,
    )

    val topics: List<String> get() = all.mapNotNull { it.topic }

    fun guide(topic: String): String? = all.find { it.topic == topic }?.guide()

    val quickSteps: List<QuickStep> get() = DeviceSteps.all + all.flatMap { it.quickSteps }

    fun ownerFiles(filesDir: File): List<File> = all.flatMap { it.ownerFiles(filesDir) }

    fun load(context: Context, features: List<Feature> = all) {
        for (f in features) apart(f, "loaded", Unit) { f.load(context) }
    }

    fun commands(scope: FeatureScope, features: List<Feature> = all): List<Command> =
        features.flatMap { f -> apart(f, "offered to Muse", emptyList()) { f.commands(scope) } }

    /** One feature that fails does not take the others with it. */
    private fun <T> apart(feature: Feature, what: String, without: T, step: () -> T): T = try {
        step()
    } catch (e: Exception) {
        Log.e("MuseRooms", "${feature.javaClass.simpleName} is not $what: ${e.javaClass.simpleName}")
        without
    }
}

/** What the owner allowed Muse to read from now on. It has no command: the others ask it. */
private object AllowedFeature : Feature {
    override fun load(context: Context) = MuseReadGate.load(context.getSharedPreferences(MuseReadGate.PREFS, Context.MODE_PRIVATE))
    override fun commands(scope: FeatureScope) = emptyList<Command>()
    override suspend fun forgetOwner(context: Context, home: FeatureHome) = MuseReadGate.forgetOwner()
}

/** The pictures of the last conversation; they come by the chat. */
private object PictureFeature : Feature {
    override fun load(context: Context) = conversationPictures.load(File(context.filesDir, ChatPictures.FOLDER))
    override fun commands(scope: FeatureScope) = PictureCommands(conversationPictures.full, guard = scope.checkPaired).all()
    override fun ownerFiles(filesDir: File) = listOf(File(filesDir, ChatPictures.FOLDER))
    override suspend fun forgetOwner(context: Context, home: FeatureHome) = load(context)
}

private object SceneFeature : Feature {
    override val topic = "scene"
    override fun guide() = RoomGuide.GUIDE
    override fun load(context: Context) = RoomControls.load(context)
    override fun commands(scope: FeatureScope) = RoomControls.commands(VmFiles.on(scope.session), guard = scope.checkPaired)
    override fun ownerFiles(filesDir: File) = listOf(File(filesDir, RoomControls.FOLDER))
    // The store has wiped the files: loading again empties what is shown.
    override suspend fun forgetOwner(context: Context, home: FeatureHome) = RoomControls.load(context)
}

private object WidgetFeature : Feature {
    override val topic = "widgets"
    override fun guide() = WidgetGuide.text()
    override fun load(context: Context) = WidgetControls.load(context)
    override fun commands(scope: FeatureScope) =
        WidgetControls.commands(VmFiles.on(scope.session), ran = scope.home::ran, guard = scope.checkPaired)
    override val quickSteps get() = WidgetControls.quickSteps
    override fun ownerFiles(filesDir: File) = listOf(File(filesDir, WidgetControls.FOLDER))
    override suspend fun forgetOwner(context: Context, home: FeatureHome) = forgetEach({ WidgetControls.load(context) }, { WidgetControls.hideShown() })
}

private object NoticeFeature : Feature {
    override val topic = "notices"
    override fun guide() = NoticeGuide.GUIDE
    override fun load(context: Context) = NoticeControls.load(context)
    override fun commands(scope: FeatureScope) = NoticeCommands(NoticeControls, guard = scope.checkPaired).all()
    override fun ownerFiles(filesDir: File) = listOf(File(filesDir, NoticeControls.FILE))
    override suspend fun forgetOwner(context: Context, home: FeatureHome) = NoticeControls.load(context)
}

private object BrowserFeature : Feature {
    override val topic = "browser"
    override fun guide() = BrowserGuide.GUIDE
    override fun commands(scope: FeatureScope) = BrowserCommands(SpaceControls, BrowserControls, scope.checkPaired).all()
    /** The muse.ai panel's sign-in belongs to the owner too. CookieManager wants the main thread. */
    override suspend fun forgetOwner(context: Context, home: FeatureHome) = withContext(Dispatchers.Main) {
        // An open page would still show what is theirs, and could keep something again until it has faded out.
        SpaceControls.close()
        delay(PAGE_GONE_MS)
        WebStorage.getInstance().deleteAllData()
        val cookies = CookieManager.getInstance()
        withTimeout(COOKIES_MS) { suspendCancellableCoroutine { done -> cookies.removeAllCookies { if (done.isActive) done.resume(Unit) } } }
        withContext(Dispatchers.IO) { cookies.flush() }
        // The pages themselves, as the disk keeps them. Any web view reaches the one cache of the app.
        WebView(context).run { clearCache(true); destroy() }
    }

    private const val COOKIES_MS = 10_000L
    private const val PAGE_GONE_MS = 600L
}

private object QuickActionFeature : Feature {
    override fun load(context: Context) = QuickActions.load(context, Features.quickSteps)
    override fun commands(scope: FeatureScope) = QuickCommands(QuickActions, scope.checkPaired).all()
    override fun ownerFiles(filesDir: File) = listOf(File(filesDir, QuickActions.FILE))
    override suspend fun forgetOwner(context: Context, home: FeatureHome) = QuickActions.forget()
}

/** The phone itself is [OwnerPhone]; here is what Muse may ask of it. */
private object PhoneFeature : Feature {
    override val topic = "phone"
    override fun guide() = PhoneGuide.GUIDE
    override fun commands(scope: FeatureScope) =
        PhoneCommands.commands(scope.checkPaired, scope.context, scope.home.phone) { scope.home.sendRecording(scope.session, it) } +
            RecordingCommands.commands(scope.checkPaired, scope.context, scope.home.phone)
    override val quickSteps get() = listOf(QuickStep("phone.hang_up", inPhrases = false))
    override fun ownerFiles(filesDir: File) =
        listOf(PhoneNotices.LOG_FILE, PhoneNotices.PLAIN_LOG_FILE, AppIcons.FOLDER).map { File(filesDir, it) }
    override suspend fun forgetOwner(context: Context, home: FeatureHome) = forgetEach(
        { PhoneNotices.forgetOwner() },
        // A call being recorded now: the tape stops here, and what it has is kept, for a day like any other.
        { home.phone.echo?.recording = false },
        { CallSummary.recordings(context).clear() },
        { home.phone.recordCalls(false) },
    )
}

/** Its log also holds whether the owner was near. */
private object LightFeature : Feature {
    override fun commands(scope: FeatureScope) = LightCommands.commands(scope.checkPaired)
    override fun ownerFiles(filesDir: File) = listOf(Sensors.LOG_FILE, Sensors.PLAIN_LOG_FILE).map { File(filesDir, it) }
    override suspend fun forgetOwner(context: Context, home: FeatureHome) = Sensors.forget()
}

private object WakeWordFeature : Feature {
    override val topic = "wakeword"
    override fun guide() = WakeWordCommands.GUIDE
    override fun commands(scope: FeatureScope) = WakeWordCommands.commands(scope.checkPaired, scope.context, scope.home.wakeWord) { path ->
        val dir = scope.context()?.cacheDir ?: throw CommandFailure("unavailable", "The device is not ready yet. Try again shortly.")
        VmFiles.fetch(VmFiles.on(scope.session), path, WakeWords.MOST_BYTES, dir)
    }
    override fun ownerFiles(filesDir: File) = listOf(VoiceRecorder.FOLDER, WakeWords.FILE).map { File(filesDir, it) }
    override suspend fun forgetOwner(context: Context, home: FeatureHome) = forgetEach(
        { VoiceRecorder.enrollment.end() }, { WakeWordSetup.forget(context) }, { home.deleteOwnWakeWord() },
    )
}
