package io.github.muserooms.wake

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import io.github.muserooms.R
import io.github.muserooms.base.CallDiagnostics
import io.github.muserooms.base.throwIfStopped
import io.github.muserooms.muse.protocol.CommandFailure
import io.github.muserooms.voice.VoiceEnrollment
import io.github.muserooms.voice.WakeCourse
import io.github.muserooms.voice.WakeWish
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * A wake word of the owner's own, set up by asking Muse: Muse asks which word, the owner says it here ([record]), Muse
 * trains it on its VM from the recordings ([send]) and brings it back ([add]). Muse leads, and the owner decides on the
 * screen what matters: that their voice leaves the device, and that the word is used.
 */
internal class WakeWordSetup(private val recorder: VoiceRecorder, private val wakeWords: WakeWords, private val room: Room) {
    /** What the setup needs of the app. */
    interface Room {
        /** False while a conversation or anything else has the microphone. */
        val readyToRecord: Boolean
        /** Opens the recording card for [lines]; false when it cannot. */
        fun record(lines: List<VoiceEnrollment.Line>): Boolean
        /** A message with a file to the chat this Echo Show talks in; an [IOException] when it does not get there. */
        suspend fun sendToChat(text: String, mime: String, name: String, bytes: ByteArray)
        /** The owner's new word wakes it from now on. */
        fun use(word: ByteArray)
    }

    enum class Step { NONE, WAITING, RECORDING, RECORDED, SENT, IN_USE, DECLINED }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var job: Job? = null

    private fun prefs(ctx: Context): SharedPreferences = ctx.getSharedPreferences("wake_word_setup", Context.MODE_PRIVATE)

    private fun wish(ctx: Context): WakeWish? = prefs(ctx).run {
        WakeWish(getString("phrase", null) ?: return null, getString("reading", null) ?: return null)
    }

    /** What was going on when the app stopped is over: a recording ends with it. */
    private fun step(ctx: Context): Step = (Step.entries.firstOrNull { it.name == prefs(ctx).getString("step", null) } ?: Step.NONE)
        .let { if ((it == Step.WAITING || it == Step.RECORDING) && job?.isActive != true) Step.NONE else it }

    private fun go(ctx: Context, step: Step) {
        prefs(ctx).edit().putString("step", step.name).apply()
        CallDiagnostics.note("wake word setup ${step.name.lowercase()}")
    }

    fun status(ctx: Context): JSONObject = wakeWords.state.value.let { words ->
        JSONObject().put("wake_word", words.phrase).put("owners_voice_only", words.useOwn).put("learned", words.own ?: JSONObject.NULL).put("works", !words.unreadable)
            .put("setup", step(ctx).name.lowercase()).put("setup_phrase", wish(ctx)?.phrase ?: JSONObject.NULL)
            .put("recordings", recorder.count(WakeCourse.KINDS))
            .apply { if (step(ctx) == Step.SENT) put("next", AFTER_TRAINING) }
    }

    /** Opens the recording card as soon as no conversation runs, then asks whether the recordings may go to Muse. */
    @Synchronized
    fun record(ctx: Context, wish: WakeWish): JSONObject {
        wish.problem()?.let { throw CommandFailure("invalid_params", it) }
        if (job?.isActive == true || recorder.enrollment.active) throw CommandFailure("busy", "A recording is already waiting or under way on the Echo Show.")
        prefs(ctx).edit().putString("phrase", wish.phrase).putString("reading", wish.reading).apply()
        go(ctx, Step.WAITING)
        job = scope.launch {
            try { lead(ctx, wish) } catch (e: CancellationException) { throw e } catch (e: Exception) {
                Log.w(TAG, "wake word setup stopped: ${e.message}")
            }
        }
        return JSONObject().put("result", "opens when this conversation ends").put("phrase", wish.phrase).put("lines", lines(ctx, wish).size)
            .put("note", "Tell the owner: the Echo Show shows one line after another to say, about three minutes in a quiet room, the second half from about 2 m away. " +
                "Then it asks on the screen whether the recordings may be sent to you. End the conversation now, so it can begin. The recordings come to this chat as a ZIP.")
    }

    private fun lines(ctx: Context, wish: WakeWish) = WakeCourse.lines(wish.phrase,
        ctx.resources.getStringArray(R.array.wake_sentences).map { it.format(wish.phrase) }, ctx.resources.getStringArray(R.array.wake_talk).toList())

    private suspend fun lead(ctx: Context, wish: WakeWish) {
        val until = System.currentTimeMillis() + START_WITHIN_MS
        delay(SETTLE_MS)
        val lines = lines(ctx, wish)
        while (!room.readyToRecord) {
            if (System.currentTimeMillis() > until) return go(ctx, Step.NONE)
            delay(500)
        }
        // The last ones go only now: until here the owner could still have changed their mind.
        delay(SETTLE_MS)
        recorder.delete(WakeCourse.KINDS)
        if (!room.record(lines)) return go(ctx, Step.NONE)
        go(ctx, Step.RECORDING)
        val end = recorder.enrollment.session.first { it == null || it.finished }
        if (end == null) {
            recorder.delete(WakeCourse.KINDS)
            return go(ctx, Step.NONE)
        }
        // The card shows that it is done for a moment, and closes.
        recorder.enrollment.session.first { it == null }
        recorder.settled()
        go(ctx, Step.RECORDED)
        send(ctx)
    }

    /** Asks the owner, then sends the recordings to Muse's chat. Throws [CommandFailure] when it does not. */
    suspend fun send(ctx: Context): JSONObject {
        val wish = wish(ctx)
        if (wish == null || recorder.count(WakeCourse.KINDS) == 0) throw CommandFailure("not_found", "Nothing is recorded. Use wakeword.record first.")
        when (WakeAsk.ask(WakeAsk.What.SEND, wish.phrase, SEND_WAIT_MS)) {
            true -> Unit
            false -> {
                recorder.delete(WakeCourse.KINDS)
                go(ctx, Step.DECLINED)
                throw CommandFailure("declined", "The owner did not want to send the recordings. They are deleted. Do not ask again unless they ask you to.")
            }
            null -> throw CommandFailure("no_answer", "Nobody pressed 送信 on the Echo Show. The recordings are still there: wakeword.send asks once more.")
        }
        try {
            withContext(Dispatchers.IO) {
                val zip = WakeCourse.zip(wish, WakeCourse.KINDS.associateWith(recorder::read))
                room.sendToChat(ctx.getString(R.string.wake_recordings_message, wish.phrase, wish.reading), "application/zip", "wake-word-voice.zip", zip)
                Log.i(TAG, "recordings sent: ${zip.size} bytes")
            }
        } catch (e: Exception) {
            e.throwIfStopped()
            throw CommandFailure("failed", "The recordings did not reach the chat (${e.message}). They are still on the Echo Show: try wakeword.send.")
        }
        go(ctx, Step.SENT)
        return JSONObject().put("result", "sent").put("note", "The ZIP is in the chat now: train it. $AFTER_TRAINING")
    }

    /** Takes the trained word, and uses it once the owner pressed for it. [fetch] gets the file from Muse's VM. */
    suspend fun add(ctx: Context, fetch: suspend () -> ByteArray): JSONObject {
        val wish = wish(ctx) ?: throw CommandFailure("not_found", "No wake word was recorded on this Echo Show. Start with wakeword.record.")
        val bytes = fetch()
        val phrase = try {
            withContext(Dispatchers.IO) { wakeWords.check(bytes) }
        } catch (e: IllegalArgumentException) {
            throw CommandFailure("invalid_file", "This is not a wake word the Echo Show can use: ${e.message}. Send the .mrwake file that the training saved.")
        } catch (e: IOException) {
            throw CommandFailure("download_failed", "The Echo Show could not fetch the speech model it needs (${e.message}). Try again later.")
        }
        if (phrase != wish.phrase) throw CommandFailure("invalid_file", "The file is for another phrase than the one that was recorded.")
        // Until then the present word stays, so there is no moment in which anyone's voice would do.
        when (WakeAsk.ask(WakeAsk.What.USE, phrase, USE_WAIT_MS)) {
            true -> Unit
            false -> throw CommandFailure("declined", "The owner did not want to change the wake word. Nothing was changed. Do not ask again unless they ask you to.")
            null -> throw CommandFailure("no_answer", "Nobody pressed 変更 on the Echo Show. Keep the file, tell the owner it needs their press there, and call wakeword.add again when they are ready.")
        }
        withContext(Dispatchers.IO) { room.use(bytes) }
        recorder.delete(WakeCourse.KINDS)
        go(ctx, Step.IN_USE)
        return JSONObject().put("result", "in use").put("wake_word", phrase)
            .put("note", "Hey Muse no longer wakes it, in a phone call neither: the new word does. The owner can switch back in the settings (設定, ウェイクワード). " +
                "The recordings on the Echo Show are deleted. Now tell the owner to try the new word once this conversation ends, and delete the ZIP, its copies and the .mrwake file on your side.")
    }

    /** What the owner says now is not recorded any more. */
    fun stopRecording() = recorder.enrollment.end()

    /** For a new owner, too. */
    fun forget(ctx: Context) {
        job?.cancel()
        prefs(ctx).edit().clear().apply()
    }

    @Synchronized
    fun deleteRecordings(ctx: Context): JSONObject {
        if (recorder.enrollment.active) throw CommandFailure("busy", "The owner is recording just now.")
        // One that waits for the end of this conversation does not begin any more.
        job?.cancel()
        val gone = recorder.count(WakeCourse.KINDS)
        recorder.delete(WakeCourse.KINDS)
        if (step(ctx) != Step.IN_USE) go(ctx, Step.NONE)
        return JSONObject().put("result", "deleted").put("deleted", gone).put("note", "Delete the ZIP and copies you have, too.")
    }

    private companion object {
        const val TAG = "MuseRoomsVoice"
        /** How long the recording waits for the conversation it was asked in to end. */
        const val START_WITHIN_MS = 10 * 60_000L
        const val SETTLE_MS = 2_000L
        const val SEND_WAIT_MS = 120_000L
        const val USE_WAIT_MS = 60_000L
        const val AFTER_TRAINING = "When the training ends, call out to the owner by yourself with muserooms.call: that it is ready and whether to change now, or that it did not work and whether to record again. " +
            "After their yes, use wakeword.add in that conversation. All steps are in muserooms.guide topic wakeword."
    }
}
