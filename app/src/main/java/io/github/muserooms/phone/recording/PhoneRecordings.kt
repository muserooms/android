package io.github.muserooms.phone.recording

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import io.github.muserooms.base.oneRound
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.muse.protocol.LinkSession
import io.github.muserooms.phone.sound.CallTape
import io.github.muserooms.state.MuseRoomsUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Recording the phone calls taken here: the owner's switch, the tape of a call, and sending one to Muse. */
internal class PhoneRecordings(
    private val scope: CoroutineScope,
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    private val prefs: () -> SharedPreferences?,
    private val context: () -> Context?,
    /** Phone calls can be taken here. */
    private val takesCalls: () -> Boolean,
    /** The call's tape failed: it is not recorded any more. */
    private val lost: () -> Unit,
) {
    fun restore() {
        val on = prefs()?.getBoolean("record_calls", false) ?: false
        _state.update { it.copy(recordCalls = on) }
    }

    /** Records every phone call taken here, on this device only. Off until the owner turns it on. */
    fun setAll(on: Boolean) {
        prefs()?.edit()?.putBoolean("record_calls", on)?.apply()
        _state.update { it.copy(recordCalls = on) }
    }

    fun openTape(): CallTape? = context()?.let { ctx ->
        CallRecorder(CallSummary.recordings(ctx), { Log.i("MuseRoomsCall", it) }, onLost = lost)
    }

    /** Recordings go when their day is over, not only when someone looks. */
    fun keepClearing(ctx: Context) {
        scope.launch(Dispatchers.IO) {
            while (isActive) { oneRound(TAG, "clearing old recordings") { CallSummary.recordings(ctx).prune() }; delay(LOOK_MS) }
        }
    }

    /** Sends the recording of a call to the chat that is chosen now. */
    suspend fun send(session: LinkSession, number: Int): JSONObject {
        val ctx = context() ?: throw CommandFailure("unavailable", "The device is not ready yet. Try again shortly.")
        if (!takesCalls()) throw CommandFailure("unavailable", "This Echo Show is not set up for phone calls.")
        val chats = _state.value.chats ?: throw CommandFailure("unavailable", "The Echo Show cannot read which chat the owner chose. Ask them to choose one in the settings (会話先).")
        return CallSummary.send(ctx, number, session, chats.threadId)
    }

    private companion object {
        const val TAG = "MuseRooms"
        const val LOOK_MS = 10 * 60_000L
    }
}
