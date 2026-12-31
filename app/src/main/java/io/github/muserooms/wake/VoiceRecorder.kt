package io.github.muserooms.wake

import android.content.Context
import android.os.SystemClock
import android.util.Log
import io.github.muserooms.audio.EarconPlayer
import io.github.muserooms.muse.protocol.AndroidKeystoreSealer
import io.github.muserooms.voice.VoiceEnrollment
import io.github.muserooms.voice.VoiceSamples
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** The app's one [VoiceEnrollment], with where its recordings go. */
internal object VoiceRecorder {
    /** Under the app's files; goes with the pairing. */
    const val FOLDER = "voice-samples"
    private const val EXPORT = "voice-export"

    // One at a time: the recordings are numbered in the order they were spoken.
    private val writing = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    @Volatile private var kept: VoiceSamples? = null

    val enrollment = VoiceEnrollment(SystemClock::elapsedRealtime, ::play) { person, pcm ->
        writing.launch { runCatching { kept?.add(person, pcm) }.onFailure { Log.w("MuseRoomsVoice", "a recording was not kept: ${it.javaClass.simpleName}") } }
    }

    private fun play(cue: VoiceEnrollment.Cue) = when (cue) {
        VoiceEnrollment.Cue.BEGIN -> EarconPlayer.playWakeChime()
        VoiceEnrollment.Cue.TAKEN -> EarconPlayer.playStepChime()
        VoiceEnrollment.Cue.DONE -> EarconPlayer.playEndChime()
    }

    fun initialize(context: Context) {
        if (kept == null) kept = VoiceSamples(File(context.filesDir, FOLDER), AndroidKeystoreSealer("muserooms-voice"))
    }

    /** How many recordings there are of these people. */
    fun count(people: List<String>): Int = kept?.let { k -> people.sumOf(k::count) } ?: 0

    fun read(person: String): List<ByteArray> = kept?.read(person).orEmpty()

    fun delete(people: List<String>) { kept?.let { k -> people.forEach(k::delete) } }

    /** Waits until everything said so far is written. */
    suspend fun settled() = writing.launch { }.join()

    /**
     * For adb, while the training is being worked on: --es op record|cancel|list|delete|export|clear_export, --es who owner,
     * --es phrase X (or several to say in turn: X|Y|Z), --ei count N. "export" writes plain WAVs for `adb pull`; "clear_export" deletes them again.
     */
    fun command(context: Context, op: String, who: String, phrase: String, count: Int,
        record: (person: String, phrases: List<String>, count: Int) -> Boolean): String {
        initialize(context)
        val samples = kept ?: return "ERROR: not ready"
        val export = File(context.filesDir, EXPORT)
        return when (op) {
            "record" -> if (record(who, phrase.split('|').map { it.trim() }, count)) "OK: recording" else "ERROR: busy, or wrong values"
            "cancel" -> { enrollment.end(); "OK" }
            "list" -> "OK: " + samples.people().joinToString { "$it ${samples.count(it)}" }
            "delete" -> { samples.delete(who); "OK" }
            "clear_export" -> { export.deleteRecursively(); "OK" }
            "export" -> {
                val folder = File(export, who).apply { deleteRecursively(); mkdirs() }
                val wavs = samples.read(who)
                wavs.forEachIndexed { i, wav -> File(folder, "%02d.wav".format(java.util.Locale.ROOT, i + 1)).writeBytes(wav) }
                "OK: ${wavs.size} in ${folder.path}"
            }
            else -> "ERROR: unknown op"
        }
    }
}
