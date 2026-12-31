package io.github.muserooms.talk

import android.util.Log
import io.github.muserooms.muse.video.AndroidH264SurfaceDecoder
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Muse's picture in a video call: decodes it, and tells the screen when it is there and how large it is. */
internal class LiveVideo(private val _state: MutableStateFlow<MuseRoomsUiState>, private val inCall: () -> Boolean) {
    val decoder = AndroidH264SurfaceDecoder(
        onFirstFrameRendered = { w, h ->
            Log.i("MuseRooms", "First live H.264 character frame rendered (${w}x${h})")
            inCallOnly { it.copy(liveVideoActive = true, liveVideoWidth = w, liveVideoHeight = h) }
        },
        onVideoSizeChanged = { w, h -> inCallOnly { it.copy(liveVideoWidth = w, liveVideoHeight = h) } },
    )

    private fun inCallOnly(change: (MuseRoomsUiState) -> MuseRoomsUiState) =
        _state.update { s -> if (inCall() && s.callPhase != CallPhase.IDLE) change(s) else s }
}
