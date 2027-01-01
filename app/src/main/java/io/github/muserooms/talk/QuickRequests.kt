package io.github.muserooms.talk

import android.content.Context
import android.os.SystemClock
import android.util.Log
import io.github.muserooms.base.CallDiagnostics
import io.github.muserooms.base.QuickStep
import io.github.muserooms.music.MusicState
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.talk.quick.MusicOnce
import io.github.muserooms.talk.quick.QuickAction
import io.github.muserooms.talk.quick.QuickActions
import io.github.muserooms.talk.quick.QuickIntent
import io.github.muserooms.talk.quick.WidgetRef
import io.github.muserooms.widget.Widget
import io.github.muserooms.words.EndWords
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Requests in the first words of a conversation that close it once they are done: by the device itself, or by Muse. */
internal class QuickRequests(
    private val scope: CoroutineScope,
    private val actions: QuickActions,
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    private val calls: ActiveCall,
    /** Closes this conversation as a quick action. */
    private val hangUp: (call: Long) -> Unit,
    private val context: () -> Context?,
    /** Runs a device command for the owner. */
    private val run: (name: String, params: JSONObject, ownerKey: String) -> Unit,
    private val musicOnce: MusicOnce,
    private val music: StateFlow<MusicState>,
    private val widgets: StateFlow<List<Widget>>,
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
    /**
     * "Hey Muse" and then only a quick action ("次の曲", "天気予報を表示して", a phrase the owner
     * registered): closes the call and runs it. False when [said] is something else, so the
     * conversation goes on.
     */
    fun take(said: String, callStartedAt: Long, callGen: Long, ownerKey: String): Boolean {
        val named = widgets.value.sortedBy { it.stamp }.map { WidgetRef(it.name, it.words) }
        val steps = actions.match(said, music.value.active, named)
        // Debug builds only: how the first words arrived, to see why one did not match. Never in a release.
        if (io.github.muserooms.BuildConfig.DEBUG) Log.d(TAG, "Quick check: \"${EndWords.normalise(said).take(40)}\" -> ${steps?.joinToString { it.command } ?: "none"}")
        if (steps == null) {
            // Not read here, but short like a request: Muse may run it; then the call closes too.
            if (actions.enabled.value && QuickIntent.mayBeRequest(said)) startCandidate(callGen)
            return false
        }
        Log.i(TAG, "Quick action: ${steps.joinToString { it.command }}")
        // Muse hears the same words and may send the music command too: only one of them runs it.
        val runs = steps.map { step -> !step.command.startsWith("media.") || musicOnce.deviceMayRun(step.command, callStartedAt) }
        scope.launch {
            hangUp(callGen)
            withContext(Dispatchers.IO) {
                steps.forEachIndexed { i, step ->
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
        if (gen == 0L || actions.stepOf(name) == null) return
        if (gen != calls.gen || elapsedMs() > quickCandidateUntil) { quickCandidateGen = 0L; return }
        quickCandidateGen = 0L
        Log.i(TAG, "Quick action by Muse: $name")
        CallDiagnostics.record("call", "quick_action")
        scope.launch { hangUp(gen) }
    }

    private fun runStep(step: QuickAction.Step, ownerKey: String) {
        val device = object : QuickStep.Device {
            override val context get() = this@QuickRequests.context()
            override fun command(name: String, params: JSONObject) = run(name, params, ownerKey)
        }
        actions.stepOf(step.command)?.run?.invoke(device, step.params)
    }

    private companion object {
        const val TAG = "MuseRooms"
        /** How long the card stays closed for a request Muse may run; then the conversation shows. */
        const val QUICK_HOLD_MS = 3_500L
        /** How long after the words a command from Muse still counts as their quick action. */
        const val QUICK_MUSE_WINDOW_MS = 10_000L
    }
}
