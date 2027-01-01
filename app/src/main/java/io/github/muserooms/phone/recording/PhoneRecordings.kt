package io.github.muserooms.phone.recording

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import io.github.muserooms.ask.MuseReadGate
import io.github.muserooms.base.OnceReady
import io.github.muserooms.base.oneRound
import io.github.muserooms.link.ChatFile
import io.github.muserooms.muse.protocol.AndroidKeystoreSealer
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.phone.sound.CallTape
import io.github.muserooms.state.MuseRoomsUiState
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Recording the phone calls taken here: the owner's switch, the tape of a call, what is [kept], and sending one to Muse. */
internal class PhoneRecordings(
    private val scope: CoroutineScope,
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    private val prefs: () -> SharedPreferences?,
    private val context: () -> Context?,
    /** Phone calls can be taken here. */
    private val takesCalls: () -> Boolean,
    /** The call's tape failed: it is not recorded any more. */
    private val lost: () -> Unit,
    open: (Context) -> CallRecordings = {
        CallRecordings(File(it.filesDir, "call-recordings"), AndroidKeystoreSealer("muserooms-recordings"))
    },
) {
    private val onDisk = OnceReady(context, open)

    /** The recordings on this device; null before the app is ready. */
    val kept: CallRecordings? get() = onDisk.value

    fun restore() {
        val on = prefs()?.getBoolean("record_calls", false) ?: false
        _state.update { it.copy(recordCalls = on) }
    }

    /** Records every phone call taken here, on this device only. Off until the owner turns it on. */
    fun setAll(on: Boolean) {
        prefs()?.edit()?.putBoolean("record_calls", on)?.apply()
        _state.update { it.copy(recordCalls = on) }
    }

    fun openTape(): CallTape? = kept?.let {
        CallRecorder(it, { line -> Log.i("MuseRoomsCall", line) }, onLost = lost)
    }

    /** Recordings go when their day is over, not only when someone looks. */
    fun keepClearing() {
        scope.launch(Dispatchers.IO) {
            while (isActive) { oneRound(TAG, "clearing old recordings") { kept?.prune() }; delay(LOOK_MS) }
        }
    }

    /** Sends the recording of a call to the chat that is chosen now. */
    suspend fun send(gate: MuseReadGate, session: LinkSession, number: Int): JSONObject {
        val ctx = context()
        val kept = kept
        if (ctx == null || kept == null) throw CommandFailure("unavailable", "The device is not ready yet. Try again shortly.")
        if (!takesCalls()) throw CommandFailure("unavailable", "This Echo Show is not set up for phone calls.")
        val chats = _state.value.chats ?: throw CommandFailure("unavailable", "The Echo Show cannot read which chat the owner chose. Ask them to choose one in the settings (会話先).")
        return CallSummary.send(gate, ctx, kept, number) { text, name, ogg -> ChatFile.send(session, chats.threadId, text, "audio/ogg", name, ogg) }
    }

    private companion object {
        const val TAG = "MuseRooms"
        const val LOOK_MS = 10 * 60_000L
    }
}
