package io.github.muserooms.wake

import android.content.Context
import android.os.SystemClock
import android.util.Log
import io.github.muserooms.audio.EarconPlayer
import io.github.muserooms.base.OnceReady
import io.github.muserooms.muse.protocol.AndroidKeystoreSealer
import io.github.muserooms.voice.VoiceEnrollment
import io.github.muserooms.voice.VoiceSamples
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The [VoiceEnrollment] of the app, with its recordings on the disk. */
internal class VoiceRecorder(
    context: () -> Context?,
    private val earcons: EarconPlayer,
    open: (Context) -> VoiceSamples = { VoiceSamples(File(it.filesDir, FOLDER), AndroidKeystoreSealer("muserooms-voice")) },
) {
    // One at a time: the recordings are numbered in the order they were spoken.
    private val writing = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val onDisk = OnceReady(context, open)

    /** The recordings on this device; null before the app is ready. */
    val samples: VoiceSamples? get() = onDisk.value

    val enrollment = VoiceEnrollment(SystemClock::elapsedRealtime, ::play) { person, pcm ->
        writing.launch { runCatching { samples?.add(person, pcm) }.onFailure { Log.w("MuseRoomsVoice", "a recording was not kept: ${it.javaClass.simpleName}") } }
    }

    private fun play(cue: VoiceEnrollment.Cue) = when (cue) {
        VoiceEnrollment.Cue.BEGIN -> earcons.playWakeChime()
        VoiceEnrollment.Cue.TAKEN -> earcons.playStepChime()
        VoiceEnrollment.Cue.DONE -> earcons.playEndChime()
    }

    /** How many recordings there are of these people. */
    fun count(people: List<String>): Int = samples?.let { k -> people.sumOf(k::count) } ?: 0

    fun read(person: String): List<ByteArray> = samples?.read(person).orEmpty()

    fun delete(people: List<String>) { samples?.let { k -> people.forEach(k::delete) } }

    /**
     * The owner is gone: nothing is recorded any more, and what was said until now goes too, also what was still being
     * written. Throws when some of it stays.
     */
    suspend fun forgetOwner() {
        enrollment.end()
        settled()
        withContext(Dispatchers.IO) { samples?.deleteAll() }
    }

    /** Waits until everything said so far is written. */
    suspend fun settled() = writing.launch { }.join()

    companion object {
        /** Under the app's files; goes with the pairing. */
        const val FOLDER = "voice-samples"
        /** Where adb gets them as plain sound, while the training is worked on. Goes with the pairing, too. */
        const val EXPORT = "voice-export"
    }
}
