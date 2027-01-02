package io.github.muserooms.music

import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject

/** Music that plays or not as a test says; it remembers what was done with it. Without a [phone] there is none to play it. */
internal class FakePlayer(private val phone: Boolean = true) : MusicPlayer {
    override val state = MutableStateFlow(if (phone) MusicState(session = true, phoneConnected = true, playback = "playing") else MusicState())
    override val art = MutableStateFlow<Bitmap?>(null)
    override val stopping = MutableStateFlow(false)
    override val voicePaused = MutableStateFlow(false)
    override val asked = MutableStateFlow(0L)
    override var askedMs: Long? = null
    override val putAway = MutableStateFlow(0L)
    override val queueAsked = MutableStateFlow(0L)
    override var orders = 0
    val done = mutableListOf<String>()

    override fun execute(command: MediaCommand, params: JSONObject): JSONObject? {
        if (!phone) return null
        done += command.wire
        return JSONObject()
    }
    override fun showPlayer(ms: Long?): Boolean { done += "show"; return state.value.active }
    override fun hidePlayer() { done += "hide" }
    override fun togglePlay() { done += "toggle" }
    override fun next() { done += "next" }
    override fun previous() { done += "previous" }
    override fun pauseForPhone(): Boolean { done += "pause for the phone"; return state.value.playing }
    override fun resumeAfterPhone() { done += "resume" }
}
