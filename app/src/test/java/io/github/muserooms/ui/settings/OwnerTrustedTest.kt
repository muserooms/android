package io.github.muserooms.ui.settings

import io.github.muserooms.state.MuseRoomsUiState
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnerTrustedTest {
    private val away = MuseRoomsUiState(phoneName = "Phone", phoneConnected = false)

    @Test fun withAPinSomebodyMustShowTheyAreTheOwner() {
        assertFalse(ownerTrusted(false, away) { true })
        assertFalse(ownerTrusted(false, MuseRoomsUiState()) { true })
    }

    @Test fun openSettingsTheConnectedPhoneOrNoPinAreEnough() {
        assertTrue(ownerTrusted(true, away) { true })
        assertTrue(ownerTrusted(false, away.copy(phoneConnected = true)) { true })
        assertTrue(ownerTrusted(false, away) { false })
    }

    @Test fun aConnectedPhoneCountsOnlyWhenItIsTheOneSet() {
        assertFalse(ownerTrusted(false, MuseRoomsUiState(phoneName = "", phoneConnected = true)) { true })
    }
}
