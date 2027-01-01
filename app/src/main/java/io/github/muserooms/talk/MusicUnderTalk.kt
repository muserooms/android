package io.github.muserooms.talk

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
    private val volume: CallVolume,
    private val music: StateFlow<MusicState> = Music.state,
) : MuseSpeech.Music {
    private var wasInCall = false

    override fun lower() {
        if (music.value.playing) volume.duck() else volume.syncVoice()
    }

    override fun raise() = volume.restore()

    /** A conversation began or ended; from one coroutine. */
    fun follow(s: MuseRoomsUiState) {
        val inCall = s.callPhase != CallPhase.IDLE
        if (inCall != wasInCall) {
            wasInCall = inCall
            if (!inCall) raise() else lower()
        }
    }

    /** Music started during the call (Muse played it, or the phone did) goes down too. */
    suspend fun followMusic() {
        music.collect { m ->
            oneRound("MuseRooms", "turning the music down") {
                val inCall = state.value.callPhase != CallPhase.IDLE
                if (inCall && m.playing && !volume.ducked) volume.duck()
            }
        }
    }
}
