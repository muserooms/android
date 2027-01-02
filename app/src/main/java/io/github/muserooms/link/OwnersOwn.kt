package io.github.muserooms.link

import io.github.muserooms.muse.protocol.AvatarAssets
import io.github.muserooms.state.ChatTargets
import io.github.muserooms.state.MuseRoomsUiState

/** What is saved of the owner with this [key], who may be new here; an empty key is nobody. */
internal class OwnersOwn(
    val key: String,
    val avatar: AvatarAssets,
    /** Null when the chats cannot be read. */
    val chats: () -> ChatTargets?,
    val pinned: () -> String,
)

/** Whether the screen shows this owner already. */
internal fun MuseRoomsUiState.isOf(ownerKey: String) = ownerKey.isNotEmpty() && pairedOwnerKey == ownerKey

/**
 * The screen for the owner of [own]. What it shows already stays while that is the same person; of anybody else it takes
 * nothing over: neither what was said, nor their chats, their note, or the name and the looks of their Muse.
 */
internal fun MuseRoomsUiState.shownTo(own: OwnersOwn): MuseRoomsUiState {
    if (!isOf(own.key)) return copy(
        pairedOwnerKey = own.key, chats = own.chats(), avatarAssets = own.avatar, pinnedNotice = own.pinned(),
        transcriptText = "", museName = "Muse",
    )
    val hasLooks = avatarAssets.ownerKey == own.key && avatarAssets.hasAnyMedia
    return if (hasLooks) this else copy(avatarAssets = own.avatar)
}
