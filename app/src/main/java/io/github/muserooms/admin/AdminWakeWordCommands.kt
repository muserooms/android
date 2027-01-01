package io.github.muserooms.admin

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.muserooms.service.MuseRoomsRuntime
import io.github.muserooms.voice.WakeWish
import io.github.muserooms.wake.MicTap
import io.github.muserooms.wake.WakeAsk
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** The wake word from ADB: trying the detector, the owner's own word, and the recordings for it. */
internal val WAKE_WORD_ADMIN: Map<String, AdminCommand> = mapOf(
    "io.github.muserooms.ACTION_WAKE_TEST" to AdminCommand(debugOnly = true) { context, intent -> wakeTest(context, intent) },
    "io.github.muserooms.ACTION_MIC_TAP" to AdminCommand(debugOnly = true) { context, _ -> micTap(context) },
    "io.github.muserooms.ACTION_WAKE_WORD" to AdminCommand { context, intent -> wakeWord(context, intent) },
    "io.github.muserooms.ACTION_VOICE" to AdminCommand { context, intent -> voice(context, intent) },
)

private fun BroadcastReceiver.wakeTest(context: Context, intent: Intent) {
    // Debug builds only: feeds cache/<file> (24 kHz mono 16-bit WAV) to a fresh detector.
    val name = intent.getStringExtra("file") ?: "mic.wav"
    val sens = runCatching { io.github.muserooms.muse.wakeword.WakeSensitivity.valueOf(intent.getStringExtra("sensitivity") ?: "DEFAULT") }
        .getOrDefault(io.github.muserooms.muse.wakeword.WakeSensitivity.DEFAULT)
    resultData = runCatching {
        // One of the files there: a name cannot lead out of the cache.
        val f = context.cacheDir.listFiles().orEmpty().find { it.isFile && it.name == name } ?: error("no such file in the cache")
        val b = f.readBytes()
        val pcm = java.nio.ByteBuffer.wrap(b, 44, b.size - 44).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        val all = ShortArray(pcm.remaining()).also { pcm.get(it) }
        val det = MuseRoomsRuntime.wakeWords.openHeyMuse(sens)
        var hits = 0; var peak = 0f
        try {
            var i = 0
            while (i < all.size) {
                val n = minOf(480, all.size - i)
                if (det.feed(all.copyOfRange(i, i + n), n)) { hits++; det.reset() }
                peak = maxOf(peak, det.takePeakScore())
                i += n
            }
        } finally { det.close() }
        "OK: hits=$hits peak=${"%.2f".format(peak)} samples=${all.size} ($sens)"
    }.getOrElse { "ERROR: ${it.message}" }
    resultCode = 0
}

private fun BroadcastReceiver.micTap(context: Context) {
    // Debug builds only: writes the last 8 s the wake word detector heard to cache/mic.wav.
    val bytes = MicTap.writeWav(java.io.File(context.cacheDir, "mic.wav"))
    MicTap.clear()
    resultData = "OK: $bytes bytes"
    resultCode = 0
}

private fun BroadcastReceiver.wakeWord(context: Context, intent: Intent) {
    // --es op status|install|own|hey_muse|delete; install reads files/wake.mrwake, put there with adb, and deletes it.
    // setup --es phrase X --es reading Y starts what wakeword.record does; ask --es what send|use --es phrase X only shows the question.
    val pending = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
        val answer = runCatching {
            when (intent.getStringExtra("op") ?: "status") {
                "status" -> "OK: ${MuseRoomsRuntime.wakeWords.state.value}"
                "install" -> {
                    val file = File(context.filesDir, "wake.mrwake")
                    try { "OK: ${MuseRoomsRuntime.wakeWords.install(file.readBytes())}" } finally { file.delete() }
                }
                "own" -> if (MuseRoomsRuntime.useOwnWakeWord(true)) "OK" else "ERROR: no learned word"
                "hey_muse" -> { MuseRoomsRuntime.useOwnWakeWord(false); "OK" }
                "setup" -> "OK: " + MuseRoomsRuntime.wakeWordSetup.record(context.applicationContext,
                    WakeWish.of(intent.getStringExtra("phrase") ?: "", intent.getStringExtra("reading") ?: ""))
                "ask" -> "OK: " + WakeAsk.ask(if (intent.getStringExtra("what") == "use") WakeAsk.What.USE else WakeAsk.What.SEND,
                    intent.getStringExtra("phrase") ?: "", 8_000L)
                "delete" -> { MuseRoomsRuntime.deleteOwnWakeWord(); "OK" }
                else -> "ERROR: unknown op"
            }
        }.getOrElse { "ERROR: ${it.message}" }
        pending.resultCode = if (answer.startsWith("OK")) 0 else 1
        pending.resultData = answer
        pending.finish()
    }
}

private fun BroadcastReceiver.voice(context: Context, intent: Intent) {
    val pending = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
        val answer = runCatching {
            RecordedVoices(MuseRoomsRuntime.voiceRecorder, context.filesDir, MuseRoomsRuntime::recordVoice).run(intent.getStringExtra("op") ?: "list",
                intent.getStringExtra("who") ?: "owner", intent.getStringExtra("phrase") ?: "", intent.getIntExtra("count", 20))
        }.getOrElse { "ERROR: ${it.message}" }
        pending.resultCode = if (answer.startsWith("OK")) 0 else 1
        pending.resultData = answer
        pending.finish()
    }
}
