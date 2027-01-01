package io.github.muserooms.ui.standby

import android.graphics.Bitmap
import io.github.muserooms.music.MediaCommand
import io.github.muserooms.music.MusicPlayer
import io.github.muserooms.music.MusicState
import io.github.muserooms.notice.scheduled.NoticeControls
import io.github.muserooms.widget.Widget
import io.github.muserooms.widget.WidgetControls
import java.time.LocalDate
import java.time.LocalTime

/** The phone's music, as the cards see and control it. */
internal interface MusicSource {
    val state: MusicState
    val art: Bitmap?
    /** Muse or a voice command paused it. */
    val voicePaused: Boolean
    /** It was told to stop here, while its sound still fades. */
    val stopping: Boolean
    /** How long the player that was asked for last stays, or null for its usual time. */
    val askedMs: Long?
    fun previous()
    fun togglePlay()
    fun next()
    /** Plays the track at [index] of the queue, counted from 1. */
    fun playItem(index: Int)
}

/** The music of [player]. */
internal class PlayerMusic(private val player: MusicPlayer) : MusicSource {
    override val state get() = player.state.value
    override val art get() = player.art.value
    override val voicePaused get() = player.voicePaused.value
    override val stopping get() = player.stopping.value
    override val askedMs get() = player.askedMs
    override fun previous() = player.previous()
    override fun togglePlay() = player.togglePlay()
    override fun next() = player.next()
    override fun playItem(index: Int) {
        player.execute(MediaCommand.PLAY_ITEM, org.json.JSONObject().put("index", index))
    }
}

/** The widgets Muse made. */
internal interface WidgetSource {
    val all: List<Widget>
    /** The one Muse asked for with widget.show, or null. */
    val askedName: String?
    fun hideAsked()
    fun current(nowMs: Long, now: LocalTime): Widget?
    fun forSide(right: Boolean, nowMs: Long, now: LocalTime): Widget?
    fun stack(right: Boolean): List<Widget>
}

internal class MuseWidgets(private val widgets: WidgetControls, private val notices: NoticeControls) : WidgetSource {
    override val all get() = widgets.widgets.value
    override val askedName get() = widgets.shown.value?.name
    override fun hideAsked() = widgets.hideShown()
    override fun current(nowMs: Long, now: LocalTime) = widgets.current(nowMs, now) { rests(it, now) }
    override fun forSide(right: Boolean, nowMs: Long, now: LocalTime) = widgets.forSide(right, nowMs, now) { rests(it, now) }
    override fun stack(right: Boolean) = widgets.stack(right)

    /** A widget of a notice for some days only holds another day's news on the others. */
    private fun rests(w: Widget, now: LocalTime) = w.from?.let { notices.restsNow(w.name, it, LocalDate.now().atTime(now)) } ?: false
}
