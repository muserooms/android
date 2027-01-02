package io.github.muserooms.ui

import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.media.AudioManager
import android.os.SystemClock
import android.provider.Settings
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.JsResult
import android.webkit.WebView
import android.widget.ImageView
import io.github.muserooms.R
import io.github.muserooms.ask.MuseReads
import io.github.muserooms.ask.OwnerAsk
import io.github.muserooms.ask.OwnerPin
import io.github.muserooms.base.PreviewSamples
import io.github.muserooms.service.MuseRoomsRuntime
import io.github.muserooms.service.MuseRoomsService
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.Problem
import io.github.muserooms.talk.pictures.conversationPictures
import io.github.muserooms.ui.room.RoomView
import io.github.muserooms.ui.standby.StandbyHost
import io.github.muserooms.ui.standby.StandbyScreen
import io.github.muserooms.update.AppUpdater
import io.github.muserooms.update.findsNow
import java.io.File
import java.lang.reflect.Proxy
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog

/**
 * The whole app on the computer, from its start to its end, with the samples for screenshots in place of Muse and the
 * phone: that its parts are put together and follow the state. What each part does is tested on its own.
 */
@RunWith(WholeApp::class)
class MainActivityTest {
    @get:Rule val disk = TemporaryFolder()
    init { placeForTheApp() }

    private val running = Robolectric.buildActivity(MainActivity::class.java).setup()
    private val activity = running.get()
    private val screen = OnScreen.of(activity)
    private val samples = PreviewSamples.of(Locale.JAPANESE)
    private val state get() = MuseRoomsRuntime.state.value

    /** The app goes on in the next test, as it does without its screen. */
    @After
    fun close() {
        MuseRoomsRuntime.pages.close()
        MuseRoomsRuntime.setResting(false)
        MuseRoomsRuntime.attachStoreForTest(null, null, MuseRoomsUiState())
        show("reset")
        running.pause().stop().destroy()
    }

    private fun show(vararg modes: String) { for (mode in modes) { MuseRoomsRuntime.applyUiPreview(mode); screen.pass(1_500) } }
    private fun has(text: String) = screen.texts().any { text in it }
    private fun assertShows(text: String) = assertTrue("$text in ${screen.texts()}", has(text))

    /** The home screen of a set up Echo Show, at a time of the samples. */
    private fun home() { show("standby"); if (has("あとで")) screen.tap("あとで"); show("clock"); if (has("はじめる")) screen.tap("はじめる"); screen.pass(1_500) }

    private fun key(code: Int, heldMs: Long = 100) {
        val at = SystemClock.uptimeMillis()
        activity.dispatchKeyEvent(KeyEvent(at, at, KeyEvent.ACTION_DOWN, code, 0))
        activity.dispatchKeyEvent(KeyEvent(at, at + heldMs, KeyEvent.ACTION_UP, code, 0))
        screen.pass(1_000)
    }

    @Suppress("DEPRECATION")
    private fun back() { activity.onBackPressed(); screen.pass(1_000) }

    @Test
    fun `a new Echo Show starts with the setup`() {
        screen.pass(1_000)
        assertShows("SDKトークンを登録")
        assertFalse(state.isPaired)
    }

    @Test
    fun `the home screen shows the time, and its mark opens the settings`() {
        home()
        assertShows("10:08")
        screen.tap("設定")
        assertShows("自動終了（無音時）")
        back()
        assertFalse(has("自動終了（無音時）"))
        assertShows("10:08")
    }

    @Test
    fun `the home screen hears of a newer version of the app`() {
        val host = MainActivity::class.java.getDeclaredField("standbyHost").apply { isAccessible = true }.get(activity) as StandbyHost
        assertNull(host.newerVersion)
        MuseRoomsRuntime.updater.findsNow(AppUpdater.Found("99.0.0", ""))
        try { assertEquals("99.0.0", host.newerVersion) } finally { MuseRoomsRuntime.updater.findsNow(null) }
    }

    @Test
    fun `a new room Muse made comes onto the screen`() {
        home()
        val room = MainActivity::class.java.getDeclaredField("room").apply { isAccessible = true }.get(activity) as RoomView
        val picture = RoomView::class.java.getDeclaredField("picture").apply { isAccessible = true }.get(room) as ImageView
        val files = object : ContextWrapper(activity) { override fun getFilesDir() = disk.root }
        fun width() = (picture.drawable as? BitmapDrawable)?.bitmap?.width
        assertNull(width())
        val made = File(disk.root, "room/background.png").apply { parentFile!!.mkdirs() }
        made.outputStream().use { Bitmap.createBitmap(1440, 480, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) }
        try {
            MuseRoomsRuntime.scene.load(files)
            screen.until { width() != null }
            assertEquals(1440, width())
        } finally {
            made.delete()
            MuseRoomsRuntime.scene.load(files)
        }
    }

    @Test
    fun `a conversation takes the place of the clock, and back ends it`() {
        home()
        show("conversation")
        assertShows(samples.answer)
        assertFalse(has("10:08"))
        show("side_chat")
        assertShows(samples.chat)
        back()
        assertEquals(CallPhase.IDLE, state.callPhase)
        assertShows("10:08")
    }

    /** Else nobody could see who calls, answer or hang up. */
    @Test
    fun `a call of the phone comes over the settings and a web page`() {
        home()
        screen.tap("設定")
        show("phone_ringing")
        assertShows(samples.people.first())
        assertFalse(has("自動終了（無音時）"))
        show("reset"); home()
        MuseRoomsRuntime.pages.show(); screen.pass(1_000)
        show("phone_ringing")
        assertNull(MuseRoomsRuntime.pages.open.value)
        assertShows(samples.people.first())
    }

    @Test
    fun `Muse calls, rests or is away, and the screen tells`() {
        home()
        show("muse_calling")
        assertShows(samples.topic)
        show("reset"); home()
        show("unreachable")
        val line = activity.getString(R.string.standby_open_muse)
        assertFalse("a short outage is not put in words", line in screen.texts())
        screen.pass(121_000)
        assertShows(line)
        show("reset"); home()
        assertFalse(line in screen.texts())
        show("call_failed")
        assertTrue("its card is up", screen.dialog != null)
    }

    /** Muse's question to the owner, as its card shows it. */
    private fun whileAsked(test: () -> Unit) {
        val asking = CoroutineScope(Dispatchers.IO).launch { runCatching { MuseRoomsRuntime.readGate.pass(MuseReads.CONTACTS, "Hanako") } }
        try {
            screen.until { screen.dialog != null }
            test()
        } finally {
            MuseRoomsRuntime.readGate.question.value?.answer(OwnerAsk.Answer.DENY)
            screen.until { asking.isCompleted }
        }
    }

    /** A card has a window of its own, which gets the keys. */
    private fun cardKey(code: Int) {
        val at = SystemClock.uptimeMillis()
        for (action in listOf(KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP)) ShadowDialog.getLatestDialog().dispatchKeyEvent(KeyEvent(at, at + 50, action, code, 0))
        screen.pass(1_000)
    }

    @Test
    fun `the volume keys work while a question shows`() {
        home()
        val audio = activity.getSystemService(AudioManager::class.java)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 5, 0)
        whileAsked {
            cardKey(KeyEvent.KEYCODE_VOLUME_UP)
            assertEquals(6, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
            cardKey(KeyEvent.KEYCODE_VOLUME_DOWN)
            assertEquals(5, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
            assertTrue("it still asks", screen.dialog != null)
        }
    }

    @Test
    fun `the top button rests the screen while a question shows, and no card stays over it`() {
        home()
        whileAsked {
            cardKey(KeyEvent.KEYCODE_F12)
            assertTrue(state.resting)
            assertNull(screen.dialog)
        }
    }

    /** The touch that wakes it must not open anything. */
    @Test
    fun `the top button rests the screen, and a touch only wakes it`() {
        home()
        key(KeyEvent.KEYCODE_F12)
        assertTrue(state.resting)
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val touch = MotionEvent.obtain(0, SystemClock.uptimeMillis(), action, 56f, 52f, 0)
            assertTrue(activity.dispatchTouchEvent(touch))
        }
        screen.pass(1_000)
        assertFalse(state.resting)
        assertFalse("no settings", has("自動終了（無音時）"))
        key(KeyEvent.KEYCODE_F12, heldMs = 1_500)
        assertFalse("held long it is the microphone's", state.resting)
    }

    private fun touch(x: Float, action: Int, y: Float = 300f) {
        activity.dispatchTouchEvent(MotionEvent.obtain(SystemClock.uptimeMillis(), SystemClock.uptimeMillis(), action, x, y, 0))
    }
    private fun tapAt(x: Float) { touch(x, MotionEvent.ACTION_DOWN); touch(x, MotionEvent.ACTION_UP); screen.pass(1_500) }
    private fun swipe(from: Float, to: Float) {
        touch(from, MotionEvent.ACTION_DOWN)
        for (i in 1..10) { touch(from + (to - from) * i / 10, MotionEvent.ACTION_MOVE); screen.pass(20) }
        touch(to, MotionEvent.ACTION_UP); screen.pass(2_000)
    }

    @Test
    fun `a tap beside Muse or a swipe brings the talk card, and the next takes it away`() {
        val hint = activity.getString(R.string.talk_card_hint, "Muse")
        home()
        tapAt(820f)
        assertShows(hint)
        // Muse has moved over to the left: beside her is the middle now.
        tapAt(480f)
        assertFalse(has(hint))
        swipe(700f, 200f)
        assertShows(hint)
        swipe(200f, 700f)
        assertFalse(has(hint))
    }

    /** The samples have no link to Muse, so nothing can start. */
    @Test
    fun `a tap on Muse or the talk card starts nothing without a link`() {
        home()
        show("offline")
        tapAt(480f)
        assertEquals(CallPhase.IDLE, state.callPhase)
        tapAt(820f)
        screen.tap(activity.getString(R.string.talk_card_hint, "Muse"))
        screen.pass(1_000)
        assertEquals(CallPhase.IDLE, state.callPhase)
    }

    /** Somebody watches without touching the screen. */
    @Test
    fun `a page that plays is neither dimmed nor closed`() {
        home()
        MuseRoomsRuntime.pages.show(); screen.pass(1_000)
        shadowOf(activity.getSystemService(AudioManager::class.java)).setIsMusicActive(true)
        screen.pass(20 * 60_000L)
        assertFalse(state.resting)
        assertTrue(MuseRoomsRuntime.pages.open.value != null)
        // Its end is where the time untouched counts again.
        shadowOf(activity.getSystemService(AudioManager::class.java)).setIsMusicActive(false)
        screen.pass(2_000)
        assertNull(MuseRoomsRuntime.pages.open.value)
    }

    @Test
    fun `over a silent page that nobody touches the Echo Show rests, and the page closes`() {
        home()
        MuseRoomsRuntime.pages.show(); screen.pass(1_000)
        screen.pass(11 * 60_000L)
        assertTrue(state.resting && state.restListens)
        // Its going has nothing to show: the screen stays at rest.
        repeat(6) { screen.pass(60_000L); assertTrue("minute ${12 + it}", state.resting && state.restListens) }
        assertNull(MuseRoomsRuntime.pages.open.value)
        // A page that comes has.
        MuseRoomsRuntime.pages.show(); screen.pass(1_000)
        assertFalse(state.resting)
    }

    private fun webView(v: View): WebView? = when (v) {
        is WebView -> v
        is ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { webView(v.getChildAt(it)) }
        else -> null
    }

    /** It would shine over the resting screen, and the touch that wakes the Echo Show would answer the page. */
    @Test
    fun `a page's question does not stay over the resting screen`() {
        home()
        for (rests in listOf({ cardKey(KeyEvent.KEYCODE_F12) }, { screen.pass(11 * 60_000L) })) {
            MuseRoomsRuntime.pages.show(); screen.pass(1_000)
            val page = webView(activity.window.decorView)!!
            var told = 0
            val result = JsResult::class.java.constructors.single { it.parameterCount == 1 }.let { c ->
                c.newInstance(Proxy.newProxyInstance(javaClass.classLoader, arrayOf(c.parameterTypes.single())) { _, _, _ -> told++; null }) as JsResult
            }
            shadowOf(page).webChromeClient!!.onJsAlert(page, "https://a.example/", "Hello", result)
            screen.pass(1_000)
            assertTrue(screen.dialog != null)
            rests()
            assertTrue(state.resting)
            assertNull(screen.dialog)
            assertTrue("the page does not wait for ever", told > 0 || shadowOf(result).wasCancelled())
            MuseRoomsRuntime.pages.close(); screen.pass(2_000)
            tapAt(56f)
            assertFalse(state.resting)
        }
    }

    @Test
    fun `a picture left on the whole screen goes without waking the Echo Show`() {
        home()
        show("picture_full")
        val pictures = conversationPictures.full
        screen.until { has("2 / 3") }
        // It stays when the conversation ends.
        show("standby")
        pictures.open(pictures.look.value.all[1].id); screen.until { has("2 / 3") }
        screen.pass(11 * 60_000L)
        assertTrue(state.resting && state.restListens)
        repeat(6) { screen.pass(60_000L); assertTrue("minute ${12 + it}", state.resting && state.restListens) }
        assertNull(pictures.look.value.shown)
    }

    @Test
    fun `a web page takes the back key first, and an opened app stays as it is`() {
        home()
        MuseRoomsRuntime.pages.show(); screen.pass(1_000)
        assertTrue(MuseRoomsRuntime.pages.open.value != null)
        back(); back()
        assertNull(MuseRoomsRuntime.pages.open.value)
        running.newIntent(Intent())
        running.windowFocusChanged(true)
        screen.pass(500)
        assertShows("10:08")
    }

    /** What the pictures in the documents are taken of. */
    @Test
    fun `each sample shows what it stands for`() {
        home()
        // On a widget, which is a web page.
        show("pinned")
        assertTrue("朝のニュース" in state.pinnedNotice)
        show("unpin")
        assertEquals("", state.pinnedNotice)
        show("now_playing")
        assertEquals(samples.artist, MuseRoomsRuntime.music.state.value.artist)
        show("clock")
        assertNull(MuseRoomsRuntime.music.state.value.artist)
        show("streaming")
        screen.until { "おはようございます" in state.transcriptText }
        show("countdown")
        assertEquals(5, state.hangupSeconds)
        show("reset"); home()
        for (step in 1..4) { show("setup$step"); assertFalse("step $step", has("10:08")) }
        back()
        assertShows("10:08")
    }

    /** The state as the link, the phone or the microphone would make it. */
    private fun become(change: MuseRoomsUiState.() -> MuseRoomsUiState) { MuseRoomsRuntime.attachStoreForTest(null, null, state.change()); screen.pass(1_500) }

    @Test
    fun `with the microphone off a tap points at its button`() {
        home()
        become { copy(hardwareMicMuted = true) }
        val hint = activity.getString(R.string.mic_hint_press)
        assertFalse(has(hint))
        tapAt(480f)
        assertShows(hint)
        screen.pass(5_000)
        assertFalse(has(hint))
        // The notice line and the talk card say the same.
        screen.tap("タップして話す")
        assertShows(hint)
        screen.pass(5_000)
        tapAt(820f)
        screen.tap(activity.getString(R.string.talk_card_hint, "Muse")); screen.pass(1_000)
        assertShows(hint)
        become { copy(hardwareMicMuted = false) }
        assertFalse(has(hint))
    }

    @Test
    fun `a pairing that is over is made anew from the notice line`() {
        home()
        become { copy(problem = Problem(Problem.Kind.PAIR_AGAIN, "")) }
        screen.tap(activity.getString(R.string.standby_action_repair))
        assertEquals(2, state.setupOverrideStep)
        back()
        assertNull(state.setupOverrideStep)
    }

    @Test
    fun `the pictures of a conversation go through the whole screen, and back closes only them`() {
        home()
        show("picture_full")
        val next = activity.getString(R.string.cd_full_next)
        screen.until { has("2 / 3") }
        screen.tap(next)
        screen.until { has("3 / 3") }
        back()
        assertFalse(has("3 / 3"))
        assertShows(samples.answer)
    }

    /** The words stay where they are and the conversation comes up around them. */
    @Test
    fun `a conversation begun on the talk card takes its place`() {
        home()
        tapAt(820f)
        val hint = activity.getString(R.string.talk_card_hint, "Muse")
        assertShows(hint)
        val standby = MainActivity::class.java.getDeclaredField("standby").apply { isAccessible = true }.get(activity) as StandbyScreen
        // As a tap does once Muse is on the line.
        standby.talkCard.calledAt = SystemClock.elapsedRealtime()
        MuseRoomsRuntime.applyUiPreview("conversation")
        // The conversation opens after 0.8 s, and the card closes with the next whole second.
        screen.pass(2_000)
        assertFalse(standby.talkCard.open)
        assertEquals(0L, standby.talkCard.calledAt)
        assertShows(samples.answer)
    }

    @Test
    fun `the passcode is asked for before the settings, and back closes the pad`() {
        home()
        OwnerPin.of(activity).set("1234")
        try {
            screen.tap("設定"); screen.pass(1_000)
            assertFalse(has("自動終了（無音時）"))
            assertTrue(screen.texts().containsAll(listOf("1", "9", "OK")))
            back()
            assertFalse("OK" in screen.texts())
            assertShows("10:08")
        } finally { OwnerPin.of(activity).clear() }
    }

    /** Else anyone could put the Echo Show on a network of theirs. */
    @Test
    fun `the Wi-Fi settings open from the notice line for the owner only`() {
        home()
        become { copy(problem = Problem(Problem.Kind.NO_WIFI, ""), linkConnected = false) }
        screen.pass(121_000) // A short outage is not put in words.
        fun hold() { screen.named(activity.getString(R.string.standby_no_wifi)).performLongClick(); screen.pass(1_000) }
        fun opened() = shadowOf(activity).nextStartedActivity?.action
        generateSequence(::opened).toList()
        OwnerPin.of(activity).set("1234")
        try {
            hold()
            assertNull(opened())
            "1234".forEach { screen.tap(it.toString()) }
            screen.tap("OK")
            assertEquals(Settings.ACTION_WIFI_SETTINGS, opened())
        } finally { OwnerPin.of(activity).clear() }
        hold()
        assertEquals("no passcode, no question", Settings.ACTION_WIFI_SETTINGS, opened())
    }

    @Test
    fun `the setup asks for the token and a passcode`() {
        home()
        become { copy(hasSdkToken = false, isPaired = false) }
        screen.tap("画面で入力")
        assertTrue("where it is typed", screen.dialog != null)
        ShadowDialog.getLatestDialog().dismiss()
        become { copy(hasSdkToken = true, isPaired = true, setupOverrideStep = 3) }
        screen.tap("パスコードを設定")
        assertTrue(screen.texts().containsAll(listOf("1", "9", "OK")))
        back()
        assertFalse("OK" in screen.texts())
    }

    /** Muse may not call anybody by itself. */
    @Test
    fun `a call Muse is asked to make waits for the owner's yes`() {
        home()
        val asked = CoroutineScope(Dispatchers.Main).launch { MuseRoomsRuntime.askedPhone.callOut.sample(samples) }
        screen.pass(1_500)
        assertShows(samples.people.first())
        screen.tap(activity.getString(R.string.dialog_call_out_call))
        screen.until { asked.isCompleted }
        assertNull(MuseRoomsRuntime.askedPhone.callOut.card.value)
        screen.pass(1_500)
        assertShows("10:08")
    }

    /** The clock stays off Muse's white, but the question may not go with it. */
    @Test
    fun `the question whether to call shows in a conversation with video, too`() {
        home()
        show("video_call")
        val asked = CoroutineScope(Dispatchers.Main).launch { MuseRoomsRuntime.askedPhone.callOut.sample(samples) }
        screen.pass(1_500)
        assertShows(samples.people.first())
        assertFalse(has("10:08"))
        screen.tap(activity.getString(R.string.dialog_call_out_call))
        screen.until { asked.isCompleted }
        screen.pass(1_500)
        assertFalse(has(samples.people.first()))
    }

    @Test
    fun `a widget Muse shows stands beside the conversation, with video and without`() {
        File(disk.root, "memo").apply { mkdirs() }.let { File(it, "index.html").writeText("memo") }
        MuseRoomsRuntime.widgets.load(disk.root)
        try {
            for (mode in listOf("conversation", "video_call")) {
                home()
                show(mode)
                assertFalse(mode, widgetShows())
                MuseRoomsRuntime.widgets.showFor("memo", 60); screen.pass(1_500)
                assertTrue(mode, widgetShows())
                MuseRoomsRuntime.widgets.hideShown(); screen.pass(1_500)
                assertFalse(mode, widgetShows())
                show("reset")
            }
        } finally { noMoreWidgets() }
    }

    /** A widget's page can be seen: every view it is in shows. */
    private fun widgetShows(): Boolean {
        fun pages(v: View): List<WebView> = if (v is WebView) listOf(v) else (v as? ViewGroup)?.children?.flatMap(::pages)?.toList().orEmpty()
        return pages(screen.root).any { it.isShown }
    }
    private val ViewGroup.children get() = (0 until childCount).asSequence().map(::getChildAt)

    @Test
    fun `the edge lights while Muse listens and speaks`() {
        home()
        fun edge() = Bitmap.createBitmap(960, 480, Bitmap.Config.ARGB_8888).also { activity.window.decorView.draw(Canvas(it)) }.getPixel(480, 1)
        val calm = edge()
        show("listening")
        val listens = edge()
        show("speaking")
        val speaks = edge()
        assertEquals("three colours", 3, setOf(calm, listens, speaks).size)
    }

    @Test
    fun `Android's answer about the permissions reaches the app`() {
        home()
        while (shadowOf(RuntimeEnvironment.getApplication()).nextStartedService != null) Unit
        activity.onRequestPermissionsResult(1, emptyArray(), IntArray(0))
        assertEquals(MuseRoomsService::class.java.name, shadowOf(RuntimeEnvironment.getApplication()).nextStartedService.component!!.className)
    }

    @Test
    fun `the volume keys change the volume`() {
        home()
        val audio = activity.getSystemService(AudioManager::class.java)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, 5, 0)
        key(KeyEvent.KEYCODE_VOLUME_UP)
        assertEquals(6, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
        repeat(2) { key(KeyEvent.KEYCODE_VOLUME_DOWN) }
        assertEquals(4, audio.getStreamVolume(AudioManager.STREAM_MUSIC))
    }
}
