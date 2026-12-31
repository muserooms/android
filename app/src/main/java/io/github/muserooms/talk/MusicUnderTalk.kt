package io.github.muserooms.talk

import io.github.muserooms.audio.CallVolume
import io.github.muserooms.base.oneRound
import io.github.muserooms.music.BluetoothMusic
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import android.content.Context
import kotlinx.coroutines.flow.StateFlow

/** The phone's music plays on, quieter, while Muse talks. */
internal class MusicUnderTalk(private val state: StateFlow<MuseRoomsUiState>) : MuseSpeech.Music {
    private var wasInCall = false

    override fun lower(ctx: Context) {
        val music = BluetoothMusic.state.value.let { it.active && it.playback == "playing" }
        if (music) CallVolume.duck(ctx) else CallVolume.syncVoice(ctx)
    }

    override fun raise(ctx: Context) = CallVolume.restore(ctx)

    /** A conversation began or ended; from one coroutine. */
    fun follow(ctx: Context, s: MuseRoomsUiState) {
        val inCall = s.callPhase != CallPhase.IDLE
        if (inCall != wasInCall) {
            wasInCall = inCall
            if (!inCall) raise(ctx) else lower(ctx)
        }
    }

    /** Music started during the call (Muse played it, or the phone did) goes down too. */
    suspend fun followMusic(ctx: Context) {
        BluetoothMusic.state.collect { m ->
            oneRound("MuseRooms", "turning the music down") {
                val inCall = state.value.callPhase != CallPhase.IDLE
                if (inCall && m.active && m.playback == "playing" && !CallVolume.ducked) CallVolume.duck(ctx)
            }
        }
    }
}
