package io.github.muserooms.audio

import android.util.Log
import io.github.muserooms.base.CallDiagnostics
import io.github.muserooms.muse.protocol.VoicePcmSink
import java.util.Locale

/** Muse's voice in a conversation, turned up to the music's loudness ([VoiceLift]) before it is played. */
internal class LoudVoice(private val out: VoicePcmSink, private val volume: CallVolume) : VoicePcmSink by out {
    private val lift = VoiceLift(volume.voiceLiftDb)

    private val check = VoiceCheck()

    override fun write(pcm: ByteArray): Int {
        check.feed(pcm, out.queuedBytes)
        return out.write(VoicePercent.of(lift.feed(pcm, volume.voiceTrimDb)))
    }

    /** The conversation is over. */
    fun ended() {
        // Kept with the call events: the log drops lines soon.
        check.report()?.let { CallDiagnostics.note("muse voice arrived: $it") }
        val speech = lift.speechDb ?: return
        volume.voiceLiftDb = lift.liftDb
        // Loudness only, never a word: to tell whether the voice is as loud as it should be.
        Log.i(TAG, String.format(Locale.ROOT, "Muse's voice: %.1f dB, up by %.1f dB, trim %.1f dB, peaks held %.0f%%",
            speech, lift.liftDb, volume.voiceTrimDb, lift.heldShare * 100))
    }

    private companion object {
        const val TAG = "MuseRoomsVolume"
    }
}
