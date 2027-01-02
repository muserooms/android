package io.github.muserooms.link

import io.github.muserooms.R
import io.github.muserooms.base.AppTexts
import io.github.muserooms.muse.protocol.AvatarAssets
import io.github.muserooms.muse.protocol.AvatarSync
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.room.PinnedNotes
import io.github.muserooms.state.ChatTargets
import io.github.muserooms.state.MuseRoomsUiState
import io.github.muserooms.state.Problem
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Shows what is saved of the pairing: who the owner is, and their chats, avatar and pinned note. What the screen shows
 * already stays while the owner does; of another owner it takes nothing over.
 */
internal class SavedOwner(
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    private val store: () -> GadgetStateStore?,
    private val storeDir: () -> File?,
    private val texts: AppTexts,
    private val notes: PinnedNotes,
    /** Whether the app may use the microphone, or null before it has started. */
    private val micAllowed: () -> Boolean?,
    /** The control link is open, and is this owner's. */
    private val isLive: (ownerKey: String) -> Boolean,
    private val mainChatNames: () -> Set<String>,
) {
    fun show() {
        val st = store() ?: return
        val baseDir = storeDir()
        val ident = st.loadOrCreateIdentity()
        val token = try { st.loadSdkToken() } catch (_: Exception) { null }
        val initialPairing = st.loadPairing()
        val (reconciledOwner, cachedAvatar) = if (baseDir != null) {
            AvatarSync.reconcileAndLoadCache(baseDir) {
                st.loadPairing()?.pairingId ?: ""
            }
        } else {
            (st.loadPairing()?.pairingId ?: "") to AvatarAssets()
        }
        val pairing = if ((initialPairing?.pairingId ?: "") == reconciledOwner) {
            initialPairing
        } else {
            st.loadPairing()
        }
        val ownerKey = pairing?.pairingId ?: ""
        val savedAvatar = if (cachedAvatar.ownerKey == ownerKey) cachedAvatar else AvatarAssets()
        val hasMic = micAllowed() ?: _state.value.hasMicPermission
        val masked = if (!token.isNullOrBlank() && token.length >= 16) {
            "mgst_••••${token.takeLast(4)}"
        } else {
            ""
        }

        _state.update { prev ->
            if ((st.loadPairing()?.pairingId ?: "") != ownerKey) {
                return@update prev
            }
            val sameOwner = prev.isOf(ownerKey)
            val connected = sameOwner && isLive(ownerKey) && prev.linkConnected
            val own = prev.shownTo(OwnersOwn(ownerKey, savedAvatar, { ChatTargets.load(baseDir, ownerKey, mainChatNames()) }, { notes.saved(ownerKey) }))
            own.copy(
                initialized = true,
                hasMicPermission = hasMic,
                bleName = ident.bleName,
                nodeId = ident.nodeId,
                hasSdkToken = !token.isNullOrBlank(),
                sdkTokenFingerprint = if (token.isNullOrBlank()) {
                    texts.get(R.string.token_not_set, "Not set")
                } else {
                    GadgetStateStore.sdkTokenFingerprint(token)
                },
                sdkTokenMasked = masked,
                isPaired = pairing != null,
                needsPairingRepair = pairing == null && st.hasUnreadablePairing(),
                pairedUsername = pairing?.username ?: "",
                linkConnected = connected,
                vmUnreachable = sameOwner && prev.vmUnreachable,
                linkStatusText = if (pairing == null) {
                    texts.get(R.string.status_unpaired, "Unpaired")
                } else if (connected) {
                    texts.format(R.string.status_connected, "%1\$s connected", own.museName)
                } else {
                    texts.format(R.string.status_waiting_connection, "%1\$s waiting to connect", own.museName)
                },
                problem = prev.problem.takeUnless { pairing != null && it?.kind == Problem.Kind.PAIR_AGAIN },
            )
        }
    }
}
