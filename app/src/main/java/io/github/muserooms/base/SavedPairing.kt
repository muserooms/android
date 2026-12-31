package io.github.muserooms.base

import io.github.muserooms.muse.protocol.GadgetStateStore

/** Whether the saved pairing is still [owner]'s: a command from an earlier owner must not run. */
internal fun GadgetStateStore.matchesPairing(owner: String): Boolean = loadPairing()?.pairingId == owner
