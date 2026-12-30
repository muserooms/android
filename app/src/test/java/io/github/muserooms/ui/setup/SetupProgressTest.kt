package io.github.muserooms.ui.setup

import io.github.muserooms.FakeContext
import io.github.muserooms.link.PairingControls
import io.github.muserooms.service.MuseRoomsUiState
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupProgressTest {
    @Test
    fun `a device set up before the passcode screen starts at it`() {
        assertEquals(3, firstNewStep(done = 1))
    }

    @Test
    fun `a device that has been through this version is offered nothing`() {
        assertNull(firstNewStep(done = SETUP_VERSION))
    }

    @Test
    fun `the first of several new screens comes first`() {
        assertEquals(2, firstNewStep(done = 1, since = intArrayOf(1, 2, 3)))
    }

    @Test
    fun `every numbered screen has its version`() {
        assertEquals(SETUP_STEPS, SETUP_STEP_SINCE.size)
        assertEquals(SETUP_VERSION, SETUP_STEP_SINCE.max())
    }

    private val context = FakeContext(File("unused"))
    private val setup = FakePairing()
    private val home = MuseRoomsUiState(hasSdkToken = true, isPaired = true)

    @Test
    fun `an update's new screen opens once, and not again after it was seen`() {
        context.prefs("setup").putInt("done", 1)
        val progress = SetupProgress(context, setup)
        progress.offerNew(home)
        progress.offerNew(home)
        assertEquals(listOf<Int?>(3), setup.steps)
        assertTrue(progress.forUpdate)
        progress.finish()
        assertFalse(progress.forUpdate)
        SetupProgress(context, setup).offerNew(home)
        assertEquals(listOf(3, null), setup.steps)
    }

    @Test
    fun `nothing new is offered before the device is paired`() {
        val progress = SetupProgress(context, setup)
        progress.offerNew(home.copy(isPaired = false))
        assertEquals(emptyList<Int?>(), setup.steps)
        progress.offerNew(home)
        assertEquals(listOf<Int?>(3), setup.steps)
    }

    private class FakePairing : PairingControls {
        val steps = mutableListOf<Int?>()
        override fun setToken(raw: String) = Result.success(Unit)
        override fun openSetupStep(step: Int?) { steps += step }
        override fun start(force: Boolean) = Unit
        override fun stop() = Unit
    }
}
