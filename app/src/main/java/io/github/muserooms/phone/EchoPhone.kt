package io.github.muserooms.phone

import android.content.Context
import android.util.Log
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.audio.MicLoan
import io.github.muserooms.phone.calls.HandsFree
import io.github.muserooms.phone.calls.HandsFreeState
import io.github.muserooms.phone.sound.CallAudioSocket
import io.github.muserooms.phone.sound.CallEar
import io.github.muserooms.phone.sound.CallLoudness
import io.github.muserooms.phone.sound.CallTape
import io.github.muserooms.phone.sound.CallVoice
import io.github.muserooms.phone.sound.EchoMic
import io.github.muserooms.phone.sound.EchoSpeaker

/**
 * Phone calls on the Echo Show: the set phone's calls ([line]), their sound ([voice]) and how loud
 * it is ([loudness]). Only on an Echo Show with callaudio; elsewhere [install] gives null and
 * MuseRooms only shows who is calling.
 */
internal class EchoPhone(
    context: Context,
    volume: CallVolume,
    mic: MicLoan,
    chosen: () -> String?,
    /** The call or [muted] changed. Comes from other threads. */
    private val onChange: (HandsFreeState, muted: Boolean) -> Unit,
    openEar: () -> CallEar?,
    recordsAll: () -> Boolean,
    openTape: () -> CallTape?,
) {
    private val voice = CallVoice(::CallAudioSocket, { EchoSpeaker(volume) }, { EchoMic(mic) }, ::noSound, { Log.i(TAG, it) }, openEar, recordsAll, openTape)
    val loudness = CallLoudness(context, volume)
    val line = HandsFree(context, chosen, ::follow)
    @Volatile private var state = HandsFreeState()

    /** The owner talks through the Echo Show now. */
    val talking: Boolean get() = voice.running

    var muted: Boolean
        get() = voice.muted
        set(on) {
            voice.muted = on
            onChange(state, on)
        }

    /** This call is recorded now; at its start as the owner set it for all calls. */
    var recording: Boolean
        get() = voice.running && voice.recording
        set(on) {
            Log.i(TAG, if (on) "recording" else "not recording")
            voice.recording = on
            onChange(state, voice.muted)
        }

    /** The call waits while the owner talks to Muse, see [CallVoice.held]. */
    var held: Boolean
        get() = voice.held
        set(on) {
            Log.i(TAG, if (on) "call held for Muse" else "call goes on")
            voice.held = on
        }

    /** The call's sound without a call, to check the devices. The next change of a call ends it. */
    fun testSound(on: Boolean) = follow(state.copy(active = on, soundHere = on))

    private fun follow(now: HandsFreeState) {
        Log.i(TAG, "phone: $now")
        state = now
        if (talksHere(now)) {
            if (!voice.running) {
                voice.start()
                loudness.begin()
            }
        } else {
            voice.stop()
            if (!now.inCall) {
                voice.callEnded()
                loudness.end()
            }
        }
        onChange(now, voice.muted)
    }

    /** Nobody can talk here: better on the phone than a silent call. */
    private fun noSound() = line.moveToPhone()

    companion object {
        private const val TAG = "MuseRoomsCall"

        fun install(context: Context, volume: CallVolume, mic: MicLoan, chosen: () -> String?, openEar: () -> CallEar?, recordsAll: () -> Boolean, openTape: () -> CallTape?,
            onChange: (HandsFreeState, muted: Boolean) -> Unit): EchoPhone? =
            if (CallAudioSocket.installed()) EchoPhone(context, volume, mic, chosen, onChange, openEar, recordsAll, openTape).also { it.line.start() } else null

        /**
         * The sound is here while a call comes in too (the phone sends its ringtone), but nobody talks before
         * the answer. For a call the owner makes it is on from the start: the ringing at the other end is heard.
         */
        fun talksHere(state: HandsFreeState) = (state.active || state.dialing) && state.soundHere
    }
}
