package io.github.muserooms.link

import io.github.muserooms.R
import io.github.muserooms.base.AppTexts
import io.github.muserooms.command.matchesPairing
import io.github.muserooms.muse.protocol.AvatarAssets
import io.github.muserooms.muse.protocol.AvatarSync
import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.service.ErrorSeverity
import io.github.muserooms.service.MuseRoomsUiState
import io.github.muserooms.talk.ActiveCall
import io.github.muserooms.talk.ChatTargets
import io.github.muserooms.talk.EndCallSender
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Who this device belongs to: takes over a new pairing, lets go of what the last owner had open, and takes the device
 * back to the setup when the pairing is gone. What is saved of an owner is the store's to delete ([OwnerData]).
 */
internal class Pairing(
    scope: CoroutineScope,
    private val _state: MutableStateFlow<MuseRoomsUiState>,
    private val store: () -> GadgetStateStore?,
    /** Where the store keeps its files, also before there is a store. */
    private val storeDir: () -> File?,
    private val calls: ActiveCall,
    private val link: MuseLink,
    private val links: LinkCoordinator,
    private val endCalls: EndCallSender,
    private val avatars: AvatarRounds,
    private val saved: SavedOwner,
    private val texts: AppTexts,
    private val room: Room,
    radio: PairingWindow.Radio,
    pause: suspend (Long) -> Unit = { delay(it) },
) : PairingWindow.Owner {
    /** What the pairing needs of the app. */
    interface Room {
        fun closeSoundPlayer()
        fun hangUp(reason: String)
    }

    val window = PairingWindow(scope, _state, texts, radio, this, pause)

    /** Lets go of what is open for anyone but the new owner. */
    private fun evict(newOwnerKey: String) {
        endCalls.retainOwner(newOwnerKey)
        val linkOwner = link.control?.ownerKey.orEmpty()
        if (newOwnerKey.isEmpty() || (linkOwner.isNotEmpty() && linkOwner != newOwnerKey)) {
            room.closeSoundPlayer()
        }
        avatars.keepOnly(newOwnerKey)
        if (calls.active && calls.ownerKey != newOwnerKey) {
            room.hangUp("owner_switched")
        }
        val liveOwner = store()?.loadPairing()?.pairingId ?: newOwnerKey
        val cachedOwner = links.cachedVmTarget?.ownerKey
        val prewarmOwner = links.owner
        if (liveOwner.isEmpty() ||
            (cachedOwner != null && cachedOwner != liveOwner) ||
            (prewarmOwner != null && prewarmOwner != liveOwner)
        ) {
            links.clearPrewarmedVoiceLink(clearVmCache = true)
        }
    }

    /** The new pairing is saved. The connection begins while the phone still finishes. */
    override fun committed() {
        val ownerKey = store()?.loadPairing()?.pairingId ?: return
        evict(ownerKey)
        link.dropStale()
        saved.show()
        if (store()?.matchesPairing(ownerKey) != true) return
        if (!link.isLive(ownerKey)) link.connectNewOwner(ownerKey)
    }

    /** The phone is done with the pairing: the setup goes on. */
    override fun paired(ownerKey: String) {
        val st = store()
        val current = st?.loadPairing() ?: return
        // Another pairing may have come since.
        if (ownerKey.isEmpty() || ownerKey != current.pairingId) return
        evict(ownerKey)
        link.dropStale()
        saved.show()
        if (!st.matchesPairing(ownerKey)) return
        _state.update { prev ->
            if (!prev.isPaired || prev.pairedOwnerKey != ownerKey || !st.matchesPairing(ownerKey)) {
                prev
            } else {
                prev.copy(
                    pairingWindowOpen = false,
                    pairingRemainingSec = 0,
                    setupOverrideStep = 3,
                    errorSeverity = ErrorSeverity.NONE,
                    errorMessage = "",
                )
            }
        }
        if (!st.matchesPairing(ownerKey)) return
        if (!link.isLive(ownerKey)) link.connectNewOwner(ownerKey)
    }

    /** The pairing is gone, or Muse says so; nothing stops when it is still there. */
    fun unpaired(hangupReason: String, message: String) {
        val st = store()
        val stillPaired = st?.loadPairing() != null
        if (!stillPaired) {
            window.stop()
            room.closeSoundPlayer()
            link.forget()
            val baseDir = storeDir()
            if (st != null) {
                endCalls.retainOwner("")
                if (baseDir != null) {
                    AvatarSync.reconcileAndLoadCache(baseDir) { st.loadPairing()?.pairingId ?: "" }
                }
            } else {
                endCalls.clear()
                if (baseDir != null) AvatarSync.clearCache(baseDir)
            }
            links.clearPrewarmedVoiceLink(clearVmCache = true)
            avatars.forget()
            room.hangUp(hangupReason)
        }
        saved.show()
        _state.update { s ->
            if (s.isPaired || st?.loadPairing() != null) s else s.copy(
                pairedOwnerKey = "",
                chats = ChatTargets(),
                activeChatName = "",
                pairedUsername = "",
                linkConnected = false,
                linkStatusText = texts.get(R.string.status_unpaired, "Unpaired"),
                avatarAssets = AvatarAssets(),
                museName = "Muse",
                pinnedNotice = "",
                transcriptText = "",
                setupOverrideStep = if (s.hasSdkToken) 2 else 1,
                errorSeverity = ErrorSeverity.AUTH_REQUIRED,
                pairingStatusText = message,
                errorMessage = message,
            )
        }
    }

    /** True when a new token is not the one the pairing was made with (the hint is unknown for old pairings). */
    fun tokenChangesOwner(pairedHint: String, newToken: String): Boolean =
        pairedHint != "none" && pairedHint.isNotEmpty() && pairedHint != GadgetStateStore.sdkTokenHint(newToken.trim())

    /** The owner entered the SDK token. */
    fun setToken(rawToken: String): Result<Unit> {
        val st = store() ?: return Result.failure(IllegalStateException("Not initialized"))
        return try {
            val before = st.loadPairing()
            st.saveSdkToken(rawToken)
            // A token for another Muse account: the old pairing, its room, widgets, notices and
            // phrases belong to the old owner. Unpair now (that wipes them) and pair again.
            if (before != null && tokenChangesOwner(before.sdkTokenHint, rawToken)) {
                st.unpair()
                unpaired("sdk_token_changed", texts.get(R.string.status_token_changed, "The SDK token changed. Pair again."))
            }
            saved.show()
            _state.update {
                it.copy(
                    setupOverrideStep = if (!it.isPaired) 2 else it.setupOverrideStep,
                    errorSeverity = ErrorSeverity.NONE,
                    errorMessage = "",
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun openSetupStep(step: Int?) {
        _state.update { it.copy(setupOverrideStep = step) }
        if (step == null && _state.value.pairingWindowOpen) {
            window.stop()
        }
    }
}
