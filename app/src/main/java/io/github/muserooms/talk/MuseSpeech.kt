package io.github.muserooms.talk

import android.content.Context
import io.github.muserooms.audio.RecordedVoice
import io.github.muserooms.files.VmFiles
import io.github.muserooms.muse.audio.SoundPlayer
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.state.MuseRoomsUiState
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject

/** Muse's voice outside a conversation (`sound.speak`, the message of `muserooms.call`). The owner's phone comes first. */
internal class MuseSpeech(
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    private val sound: MuseSound,
    private val voice: RecordedVoice,
    private val music: Music,
    private val context: () -> Context?,
    private val inCall: () -> Boolean,
    /** The owner's phone rings or is in a call: what is said there comes first. */
    private val ownerOnPhone: () -> Boolean,
    private val fetch: suspend (LinkSession, String, File) -> ByteArray = { session, file, dir -> VmFiles.fetch(VmFiles.on(session), file, SPEAK_MAX_BYTES, dir) },
) {
    /** The phone's music, while Muse talks over it. */
    interface Music {
        fun lower(ctx: Context)
        fun raise(ctx: Context)
    }

    private val one = Mutex()

    /** Plays the MP3 [path] on Muse's VM, with Muse talking in the room meanwhile. One at a time, from its download on: a second would cut the first short. */
    suspend fun speak(session: LinkSession, path: String, onlyIf: (() -> Boolean)? = null): JSONObject {
        if (!one.tryLock()) otherSoundFirst()
        try { return speakAlone(session, path, onlyIf) } finally { one.unlock() }
    }

    private fun otherSoundFirst(): Nothing = throw CommandFailure("busy", "Wait until the current sound or conversation ends")

    private suspend fun speakAlone(session: LinkSession, path: String, onlyIf: (() -> Boolean)?): JSONObject {
        val file = path.trim().trimStart('/')
        if (file.isEmpty() || file.toByteArray().size > 255 || ".." in file.split('/') || file.any { it.code < 32 || it == '\\' }) {
            throw CommandFailure("bad_params", "Give the MP3's path on this VM, e.g. workspace/hello.mp3")
        }
        if (inCall()) throw CommandFailure("busy", "A conversation is open, so no voice can play. Write the message in the chat of that conversation: the owner sees it there at once. Or wait until it ends")
        fun phoneFirst() { if (ownerOnPhone()) throw CommandFailure("busy", "The owner's phone is ringing or in a call, so no voice can play. Write in the chat, or wait until the call ends") }
        phoneFirst()
        sound.notWhileRecording()
        fun soundFirst() { if (voice.playing || sound.player.state == SoundPlayer.State.BUSY) otherSoundFirst() }
        soundFirst()
        if (sound.muted()) throw CommandFailure("muted", "Sound is muted on the Echo Show")
        val ctx = context() ?: throw CommandFailure("unavailable", "The device is not ready yet. Try again shortly.")
        val bytes = withTimeoutOrNull(45_000L) { fetch(session, file, ctx.filesDir) }
            ?: throw CommandFailure("download_failed", "The MP3 download timed out")
        // Muse's call answered or declined, or a conversation opened, while it downloaded: no message.
        if (onlyIf != null && (!onlyIf() || inCall())) return JSONObject().put("queued", false)
        if (inCall()) throw CommandFailure("interrupted", "A conversation started")
        phoneFirst()
        sound.notWhileRecording()
        soundFirst()
        // The phone's music goes down under Muse's voice, as in a conversation.
        music.lower(ctx)
        _state.update { it.copy(museSpeaking = true) }
        val duration = try {
            voice.play(bytes, SPEAK_MAX_MS) { voiceEnded() }
        } catch (e: CancellationException) {
            voiceEnded()
            throw e
        } catch (_: Exception) {
            voiceEnded()
            throw CommandFailure("not_mp3", "Give an MP3 that plays (11 kHz or more)")
        }
        // It rang in the moment the voice took to start.
        if (ownerOnPhone()) {
            stop()
            if (onlyIf != null) return JSONObject().put("queued", false)
            throw CommandFailure("interrupted", "The owner's phone rang, so the message was not heard. Write it in the chat")
        }
        // So for a conversation, and for Muse's call that was declined: their stop found nothing playing yet.
        if (inCall() || onlyIf?.invoke() == false) {
            stop()
            if (onlyIf != null) return JSONObject().put("queued", false)
            throw CommandFailure("interrupted", "A conversation started")
        }
        return JSONObject().put("queued", true).put("bytes", bytes.size)
            .put("duration_ms", minOf(duration, SPEAK_MAX_MS)).put("truncated", duration > SPEAK_MAX_MS)
    }

    /** The voice ended or was stopped: Muse stops talking, and the music comes back up unless a call holds it down. */
    private fun voiceEnded() {
        _state.update { it.copy(museSpeaking = false) }
        if (!inCall()) context()?.let { music.raise(it) }
    }

    fun stop() {
        if (!voice.playing && !_state.value.museSpeaking) return
        voice.stop()
        voiceEnded()
    }

    private companion object {
        const val SPEAK_MAX_BYTES = 512 * 1024
        const val SPEAK_MAX_MS = 30_000
    }
}
