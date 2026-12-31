package io.github.muserooms.wake

import io.github.muserooms.audio.WakeCallGuard
import org.junit.Assert.*
import org.junit.Test

class WakeCallGuardTest {
    private val gate = WakeCallGuard()

    @Test fun aDetectionFromBeforeAResetStartsNoCall() {
        val detected = gate.generation
        assertTrue(gate.accepts(detected))
        gate.reset()
        assertFalse(gate.accepts(detected))
        assertTrue(gate.accepts(gate.generation))
    }

    @Test fun aTapAlwaysStartsACall() {
        gate.reset()
        assertTrue(gate.accepts(null))
    }
}
