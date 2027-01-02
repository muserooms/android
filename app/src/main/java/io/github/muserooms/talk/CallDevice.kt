package io.github.muserooms.talk

import android.content.Context
import android.content.Intent
import android.os.PowerManager
import android.util.Log
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.audio.EarconPlayer
import io.github.muserooms.audio.LoudVoice
import io.github.muserooms.audio.VoiceOutput
import io.github.muserooms.base.AppScreen
import io.github.muserooms.muse.audio.AndroidPcm24kTrack
import io.github.muserooms.muse.protocol.VoicePcmSink
import java.io.Closeable

/** What a conversation uses of the device: its sounds, its speaker, and the screen and CPU kept awake. */
internal interface CallDevice {
    /** Where Muse's voice goes, and what closes it. */
    class Speaker(val sink: VoicePcmSink, val closer: Closeable)

    /** How long the microphone waits out the start sound. */
    fun startSoundMs(): Long
    fun playStart()
    fun playReady()
    fun playEnd()
    fun wakeDisplayAndBringToFront()
    /** Keeps the CPU and the screen on until the returned function runs. */
    fun keepAwake(): () -> Unit
    fun openSpeaker(): Speaker
    /** Muse's voice, as loud as it should be, to the speaker's [sink]. */
    fun louder(sink: VoicePcmSink): LoudVoice
}

internal class AndroidCallDevice(private val earcons: EarconPlayer, private val volume: CallVolume, private val context: () -> Context?) : CallDevice {
    override fun startSoundMs() = maxOf(WAKE_CHIME_MUTE_MS, earcons.wakeChimeDurationMs() + 70L)
    override fun playStart() = earcons.playWakeChime()
    override fun playReady() = earcons.playReadyChime()
    override fun playEnd() = earcons.playEndChime()

    override fun wakeDisplayAndBringToFront() {
        val ctx = context() ?: return
        try {
            val pm = ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager
            @Suppress("DEPRECATION")
            val pulse = pm?.newWakeLock(
                PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                    PowerManager.ACQUIRE_CAUSES_WAKEUP or
                    PowerManager.ON_AFTER_RELEASE,
                "muserooms:wakeword_wakeup",
            )
            pulse?.acquire(10_000L)
        } catch (e: Exception) {
            Log.w("MuseRoomsCall", "the screen is not woken", e)
        }
        try {
            ctx.startActivity(AppScreen.intent(ctx).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        } catch (e: Exception) {
            Log.w("MuseRoomsCall", "the app does not come to the front", e)
        }
    }

    override fun keepAwake(): () -> Unit {
        val pm = context()?.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wl = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "muserooms:voicecall")?.apply {
            acquire(CALL_WAKE_LOCK_MS)
        }
        @Suppress("DEPRECATION")
        val screenWl = pm?.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or
                PowerManager.ACQUIRE_CAUSES_WAKEUP or
                PowerManager.ON_AFTER_RELEASE,
            "muserooms:callscreen",
        )?.apply {
            acquire(CALL_WAKE_LOCK_MS)
        }
        return {
            try {
                if (screenWl?.isHeld == true) screenWl.release()
            } catch (_: Exception) {
            }
            try {
                if (wl?.isHeld == true) wl.release()
            } catch (_: Exception) {
            }
        }
    }

    // Muse's voice on its own stream, so the music can go down while it talks.
    override fun openSpeaker() = AndroidPcm24kTrack(usage = VoiceOutput.usage).let { CallDevice.Speaker(it, it) }

    override fun louder(sink: VoicePcmSink) = LoudVoice(sink, volume)

    private companion object {
        const val WAKE_CHIME_MUTE_MS = 340L
        /** Wake locks of a call outlast its longest length; the call releases them when it ends. */
        const val CALL_WAKE_LOCK_MS = (CallTalk.CALL_LIMIT_SEC * 1000).toLong() + 60_000L
    }
}
