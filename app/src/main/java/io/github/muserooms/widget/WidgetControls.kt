package io.github.muserooms.widget

import android.content.Context
import io.github.muserooms.R
import io.github.muserooms.base.QuickStep
import io.github.muserooms.files.DeviceMedia
import io.github.muserooms.files.Media
import io.github.muserooms.files.VmFiles
import io.github.muserooms.muse.protocol.Command
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.music.MusicPlayer
import io.github.muserooms.screen.ScreenGeometry
import java.io.File
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext

/**
 * Widgets: fixed-size cards (HTML or a picture) Muse makes on its VM and saves here. Each
 * shows in its daily time window, or right away for a while when Muse calls widget.show.
 * One shows at a time, and Muse steps aside on the scene to make room for it.
 */
object WidgetControls {
    const val FOLDER = "widgets"

    private val _widgets = MutableStateFlow<List<Widget>>(emptyList())
    val widgets: StateFlow<List<Widget>> = _widgets

    /** The widget Muse asked to show now, until [until] (epoch ms); not [asked]: it only shows because it was just saved. */
    data class Shown(val name: String, val until: Long, val asked: Boolean = true)
    private val _shown = MutableStateFlow<Shown?>(null)
    /** Whether a call is on; set by the runtime. A widget shown in a call is brief by default. */
    @Volatile var inCall: () -> Boolean = { false }
    const val CALL_SECONDS = 30
    /** The phone's music player, drawn by the app: shown like a widget, but not saved. */
    const val PLAYER = "music_player"
    const val MAX_SECONDS = 600

    /** Hides the widget shown by widget.show, e.g. when the owner taps it away. */
    fun hideShown() { _shown.value = null }

    /** Shows a saved widget for [seconds], as widget.show does; false when there is none by [name]. */
    fun showFor(name: String, seconds: Int, asked: Boolean = true): Boolean {
        if (_widgets.value.none { it.name == name }) return false
        _shown.value = Shown(name, System.currentTimeMillis() + seconds * 1000L, asked)
        return true
    }
    val shown: StateFlow<Shown?> = _shown
    private var store: WidgetStore? = null

    fun load(ctx: Context) {
        store = WidgetStore(File(ctx.filesDir, FOLDER).also { it.mkdirs() })
        refresh()
    }

    /** Tests use a temp folder in place of the app's own. */
    internal fun attachDirForTest(d: File?) {
        store = d?.let(::WidgetStore)
        if (d != null) refresh() else _widgets.value = emptyList()
    }

    /** Reads the folder again, e.g. when a widget's files went missing under the screen. */
    fun refresh() { _widgets.value = store?.list() ?: return }

    internal fun store(): WidgetStore = store ?: throw CommandFailure("unavailable", "The device is not ready yet. Try again shortly.")

    /** [name] was saved. Made in a call: it shows there now, briefly, beside the conversation. */
    internal fun saved(name: String) {
        refresh()
        if (inCall()) showFor(name, CALL_SECONDS, asked = false)
    }

    /** The words [name] has are now what [change] makes of them. */
    internal suspend fun setWords(name: String, change: (List<String>) -> List<String>) {
        val kept = store()
        withContext(Dispatchers.IO) { kept.setWords(name, change) }
        refresh()
    }

    /** Deletes [name]; false when there was none. */
    internal fun remove(name: String): Boolean {
        val gone = store?.remove(name) == true
        _shown.value?.takeIf { it.name == name }?.let { _shown.compareAndSet(it, null) }
        refresh()
        return gone
    }

    /**
     * The owner's answer about [hosts] for one widget, from the screen: for good, or with [once]
     * until Muse saves the widget again. The page reloads with the new list.
     */
    fun decideHosts(name: String, hosts: Collection<String>, allow: Boolean, once: Boolean = false) {
        store?.decideHosts(name, hosts, allow, once) ?: return
        refresh()
    }

    /** The widget to show at [nowMs]: one Muse just asked for, else the first whose window is open and that does not [rest] today. */
    fun current(nowMs: Long, now: LocalTime, rest: (Widget) -> Boolean = { false }): Widget? {
        val list = _widgets.value
        _shown.value?.let { s ->
            if (nowMs < s.until) list.firstOrNull { it.name == s.name }?.let { return it }
            // Only the one whose time is over: Muse may be showing another in this very moment.
            else _shown.compareAndSet(s, null)
        }
        return list.firstOrNull { it.scheduledAt(now) && !rest(it) }
    }

    /** The widgets on one side, a stack the owner flips through with a vertical swipe. */
    fun stack(right: Boolean): List<Widget> = _widgets.value.filter { it.right == right }

    /**
     * The widget for one side, when the owner taps that side of the screen: the one asked
     * for or scheduled there now, else the one on that side saved last.
     */
    fun forSide(right: Boolean, nowMs: Long, now: LocalTime, rest: (Widget) -> Boolean = { false }): Widget? {
        current(nowMs, now, rest)?.takeIf { it.right == right }?.let { return it }
        val side = _widgets.value.filter { it.right == right }
        return side.firstOrNull { it.scheduledAt(now) && !rest(it) } ?: side.maxByOrNull { it.stamp }
    }

    /** Shows a saved widget from an adb broadcast, for checking the screen without Muse. */
    internal fun showLocally(name: String, minutes: Int, music: MusicPlayer): String {
        if (name == PLAYER) return if (minutes <= 0) { music.hidePlayer(); "OK: hidden" }
            else if (music.showPlayer()) "OK: showing $name" else "ERROR: no phone is connected for music"
        if (_widgets.value.none { it.name == name }) return "ERROR: no widget named $name"
        if (minutes <= 0) { _shown.value = null; return "OK: hidden" }
        _shown.value = Shown(name, System.currentTimeMillis() + minutes * 60_000L)
        return "OK: showing $name"
    }

    /** How long a widget asked for in a quick action stays, unless the action says otherwise. */
    const val QUICK_SECONDS = 60

    internal fun quickSteps(music: () -> MusicPlayer): List<QuickStep> = listOf(
        QuickStep("widget.show",
            check = { params ->
                val name = params.optString("name")
                if (name != PLAYER && _widgets.value.none { it.name == name }) throw CommandFailure("not_found", "No widget named $name")
            },
            label = { res, params ->
                res.getString(R.string.quick_step_widget, params.optString("name").let { if (it == PLAYER) res.getString(R.string.quick_player) else it })
            },
        ) { params ->
            val seconds = params.optInt("seconds", QUICK_SECONDS).coerceIn(5, 12 * 60 * 60)
            val name = params.optString("name")
            if (!showFor(name, seconds) && name == PLAYER) music().showPlayer(seconds * 1000L)
        },
        QuickStep("widget.hide", label = { res, _ -> res.getString(R.string.quick_step_widget_hide) }) { hideShown(); music().hidePlayer() },
    )

    internal fun commands(
        vm: VmFiles.Vm,
        music: MusicPlayer,
        geo: ScreenGeometry = ScreenGeometry.current,
        media: Media = DeviceMedia,
        ran: (String) -> Unit = {},
        guard: () -> Unit,
    ): List<Command> = WidgetCommands(this, vm, music, geo, media, ran, guard).all()
}
