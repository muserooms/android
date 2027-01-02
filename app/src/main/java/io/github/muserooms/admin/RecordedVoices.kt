package io.github.muserooms.admin

import io.github.muserooms.wake.VoiceRecorder
import java.io.File
import java.util.Locale

/**
 * The recordings of the wake word for adb, while the training is being worked on: --es op record|cancel|list|delete|export|clear_export,
 * --es who owner, --es phrase X (or several to say in turn: X|Y|Z), --ei count N. "export" writes plain WAVs under [filesDir] for
 * `adb pull`; "clear_export" deletes them again.
 */
internal class RecordedVoices(
    private val recorder: VoiceRecorder,
    private val filesDir: File,
    private val record: (person: String, phrases: List<String>, count: Int) -> Boolean,
) {
    fun run(op: String, who: String, phrase: String, count: Int): String {
        val samples = recorder.samples ?: return "ERROR: not ready"
        val export = File(filesDir, VoiceRecorder.EXPORT)
        return when (op) {
            "record" -> if (record(who, phrase.split('|').map { it.trim() }, count)) "OK: recording" else "ERROR: busy, or wrong values"
            "cancel" -> { recorder.enrollment.end(); "OK" }
            "list" -> "OK: " + samples.people().joinToString { "$it ${samples.count(it)}" }
            "delete" -> { samples.delete(who); "OK" }
            "clear_export" -> { export.deleteRecursively(); "OK" }
            "export" -> {
                // First, as it refuses a name that leads to another folder.
                val wavs = samples.read(who)
                val folder = File(export, who).apply { deleteRecursively(); mkdirs() }
                wavs.forEachIndexed { i, wav -> File(folder, "%02d.wav".format(Locale.ROOT, i + 1)).writeBytes(wav) }
                "OK: ${wavs.size} in ${folder.path}"
            }
            else -> "ERROR: unknown op"
        }
    }
}
