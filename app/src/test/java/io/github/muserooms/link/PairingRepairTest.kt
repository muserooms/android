package io.github.muserooms.link

import io.github.muserooms.muse.protocol.GadgetStateStore
import io.github.muserooms.muse.protocol.SavedPairing
import io.github.muserooms.service.MuseRoomsRuntime
import io.github.muserooms.state.MuseRoomsUiState
import java.nio.file.Files
import org.junit.Assert.*
import org.junit.Test

class PairingRepairTest {
    @Test fun setupDistinguishesAnOldUnreadableRegistrationFromANewDevice() {
        val dir = Files.createTempDirectory("pairing-ui").toFile()
        val runtime = MuseRoomsRuntime
        val store = GadgetStateStore(dir)
        try {
            runtime.attachStoreForTest(store, initialState = MuseRoomsUiState())
            runtime.refreshStateFromDisk()
            assertFalse(runtime.state.value.needsPairingRepair)
            val record = SavedPairing("test", "refresh", "device", "", "", "", "", 0, "none", "gadget-123abc")
            dir.resolve("pairing.json").writeText(record.toJson().apply { remove("pairing_id") }.toString())
            runtime.refreshStateFromDisk()
            assertFalse(runtime.state.value.isPaired)
            assertTrue(runtime.state.value.needsPairingRepair)
            store.saveNewPairing(record)
            runtime.refreshStateFromDisk()
            assertTrue(runtime.state.value.isPaired)
            assertFalse(runtime.state.value.needsPairingRepair)
        } finally {
            runtime.attachStoreForTest(null, initialState = MuseRoomsUiState())
            dir.deleteRecursively()
        }
    }
}
