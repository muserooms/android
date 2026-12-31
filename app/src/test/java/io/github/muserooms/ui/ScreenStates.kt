package io.github.muserooms.ui

import io.github.muserooms.muse.protocol.AvatarAssets
import io.github.muserooms.state.CallPhase
import io.github.muserooms.state.MuseRoomsUiState
import java.io.File

/** Any file that is there. */
internal val someFile = File("build.gradle.kts")

/** Paired, connected, with Muse's avatar: the home screen with nothing to say. */
internal val homeState = MuseRoomsUiState(
    hasSdkToken = true, isPaired = true, linkConnected = true, avatarAssets = AvatarAssets(idleClip = someFile))

internal fun talking(phase: CallPhase) = homeState.copy(callPhase = phase)
