package io.github.muserooms.talk

import android.content.Context
import io.github.muserooms.audio.CallVolume
import io.github.muserooms.base.oneRound
import io.github.muserooms.music.Music
import io.github.muserooms.music.MusicState
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import kotlinx.coroutines.flow.StateFlow

/** The phone's music plays on, quieter, while Muse talks. */
internal class MusicUnderTalk(
    private val state: StateFlow<MuseRoomsUiState>,
    private val music: StateFlow<MusicState> = Music.state,
) : MuseSpeech.Music {
    private var wasInCall = false

    override fun lower(ctx: Context) {
        if (music.value.playing) CallVolume.duck(ctx) else CallVolume.syncVoice(ctx)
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
        music.collect { m ->
            oneRound("MuseRooms", "turning the music down") {
                val inCall = state.value.callPhase != CallPhase.IDLE
                if (inCall && m.playing && !CallVolume.ducked) CallVolume.duck(ctx)
            }
        }
    }
}
