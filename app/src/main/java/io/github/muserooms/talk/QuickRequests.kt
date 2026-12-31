package io.github.muserooms.talk

import android.content.Context
import android.os.SystemClock
import android.util.Log
import io.github.muserooms.base.CallDiagnostics
import io.github.muserooms.music.BluetoothMusic
import io.github.muserooms.music.CallVolume
import io.github.muserooms.music.QuickMusic
import io.github.muserooms.room.WidgetControls
import io.github.muserooms.service.MuseRoomsUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Requests in the first words of a conversation that close it once they are done: by the device itself, or by Muse. */
internal class QuickRequests(
    private val scope: CoroutineScope,
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    private val calls: ActiveCall,
    /** Closes this conversation as a quick action. */
    private val hangUp: (call: Long) -> Unit,
    private val context: () -> Context?,
    /** Runs a device command for the owner. */
    private val run: (name: String, params: JSONObject, ownerKey: String) -> Unit,
    private val elapsedMs: () -> Long = SystemClock::elapsedRealtime,
) {
    /**
     * The call whose first words were a short request the device could not read (0: none), and
     * until when: if Muse runs one quick-capable command for it, the device closes the call.
     */
    @Volatile private var quickCandidateGen = 0L
    @Volatile private var quickCandidateUntil = 0L
    /** The call whose first words hold the talk card back ([MuseRoomsUiState.quickPending]). */
    @Volatile private var quickPendingGen = 0L
    /** What Muse may run for such a request; the call closes once it has. */
    private val museQuickCommands = setOf(
        "media.play", "media.pause", "media.next", "media.previous", "media.restart", "media.play_item",
        "media.show_queue", "audio.set_volume", "display.set_brightness", "widget.show", "widget.hide", "phone.hang_up",
    )

    /**
     * "Hey Muse" and then only a quick action ("次の曲", "天気予報を表示して", a phrase the owner
     * registered): closes the call and runs it. False when [said] is something else, so the
     * conversation goes on.
     */
    fun take(said: String, callStartedAt: Long, callGen: Long, ownerKey: String): Boolean {
        val widgets = WidgetControls.widgets.value.sortedBy { it.stamp }.map { QuickActions.WidgetRef(it.name, it.words) }
        val match = QuickActions.match(said, BluetoothMusic.state.value.active, widgets) as? QuickActions.Match.Steps
        // Debug builds only: how the first words arrived, to see why one did not match. Never in a release.
        if (io.github.muserooms.BuildConfig.DEBUG) Log.d(TAG, "Quick check: \"${EndWords.normalise(said).take(40)}\" -> ${match?.steps?.joinToString { it.command } ?: "none"}")
        if (match == null) {
            // Not read here, but short like a request: Muse may run it; then the call closes too.
            if (QuickActions.enabled.value && QuickIntent.mayBeRequest(said)) startCandidate(callGen)
            return false
        }
        Log.i(TAG, "Quick action: ${match.steps.joinToString { it.command }}")
        // Muse hears the same words and may send the music command too: only one of them runs it.
        val runs = match.steps.map { step -> !step.command.startsWith("media.") || QuickMusic.deviceMayRun(step.command, callStartedAt) }
        scope.launch {
            hangUp(callGen)
            withContext(Dispatchers.IO) {
                match.steps.forEachIndexed { i, step ->
                    if (!runs[i]) return@forEachIndexed
                    runCatching { runStep(step, ownerKey) }.onFailure { Log.w(TAG, "Quick step ${step.command} failed: ${it.message}") }
                }
            }
        }
        return true
    }

    private fun startCandidate(callGen: Long) {
        quickCandidateGen = callGen
        quickCandidateUntil = elapsedMs() + QUICK_MUSE_WINDOW_MS
        quickPendingGen = callGen
        _state.update { if (calls.isOn(callGen)) it.copy(quickPending = true) else it }
        scope.launch {
            delay(QUICK_HOLD_MS)
            showTalk(callGen)
        }
    }

    /**
     * The screen may open the card again. Muse may still close the call with a quick command until
     * [quickCandidateUntil]. Only the call that held the card back lets it go.
     */
    fun showTalk(callGen: Long) {
        if (quickPendingGen != callGen) return
        quickPendingGen = 0L
        if (_state.value.quickPending) _state.update { it.copy(quickPending = false) }
    }

    /** The owner said more than the first words: whatever Muse runs now does not close the call. */
    fun moreSaid(callGen: Long) { if (quickCandidateGen == callGen) quickCandidateGen = 0L }

    /** No conversation holds the card back any more; the caller resets the state. */
    fun callOver() { quickPendingGen = 0L }

    /** Muse ran [name] for the call's first words: when it is a quick command, close the call. */
    fun museRan(name: String) {
        val gen = quickCandidateGen
        if (gen == 0L || name !in museQuickCommands) return
        if (gen != calls.gen || elapsedMs() > quickCandidateUntil) { quickCandidateGen = 0L; return }
        quickCandidateGen = 0L
        Log.i(TAG, "Quick action by Muse: $name")
        CallDiagnostics.record("call", "quick_action")
        scope.launch { hangUp(gen) }
    }

    private fun runStep(step: QuickActions.Step, ownerKey: String) {
        when (step.command) {
            "widget.show" -> {
                val seconds = step.params.optInt("seconds", QuickActions.WIDGET_SECONDS).coerceIn(5, 12 * 60 * 60)
                val name = step.params.optString("name")
                if (!WidgetControls.showFor(name, seconds) && name == WidgetControls.PLAYER) BluetoothMusic.showPlayer(seconds * 1000L)
            }
            "widget.hide" -> { WidgetControls.hideShown(); BluetoothMusic.hidePlayer() }
            "audio.volume_up", "audio.volume_down" -> {
                val audio = context()?.getSystemService(android.media.AudioManager::class.java) ?: return
                val max = CallVolume.top(audio)
                // About a fifth of the range, a tenth for "a little"; at least one step.
                val by = maxOf(1, max / if (step.params.optBoolean("small")) 10 else 5)
                val now = CallVolume.musicIndex(audio)
                val next = (if (step.command == "audio.volume_up") now + by else now - by).coerceIn(0, max)
                run("audio.set_volume", JSONObject().put("percent", (next * 100 + max / 2) / max), ownerKey)
            }
            "display.brightness_up", "display.brightness_down" -> {
                val ctx = context() ?: return
                val level = android.provider.Settings.System.getInt(ctx.contentResolver, android.provider.Settings.System.SCREEN_BRIGHTNESS, 128)
                val percent = level * 100 / 255
                val delta = if (step.params.optBoolean("small")) 10 else 25
                val next = (if (step.command == "display.brightness_up") percent + delta else percent - delta).coerceIn(1, 100)
                run("display.set_brightness", JSONObject().put("percent", next), ownerKey)
            }
            else -> run(step.command, step.params, ownerKey)
        }
    }

    private companion object {
        const val TAG = "MuseRooms"
        /** How long the card stays closed for a request Muse may run; then the conversation shows. */
        const val QUICK_HOLD_MS = 3_500L
        /** How long after the words a command from Muse still counts as their quick action. */
        const val QUICK_MUSE_WINDOW_MS = 10_000L
    }
}
