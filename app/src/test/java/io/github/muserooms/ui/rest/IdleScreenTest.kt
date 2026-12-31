package io.github.muserooms.ui.rest

import io.github.muserooms.ui.rest.IdleScreen.Step
import org.junit.Assert.assertEquals
import org.junit.Test

class IdleScreenTest {
    private val min = 60_000L
    private fun step(idle: Long, rest: Long? = 10, page: Boolean = false, playing: Boolean = false, covered: Boolean = false) =
        IdleScreen.step(idle * min, rest?.times(min), page, playing, covered)

    @Test fun theHomeScreenRestsWhenTheOwnerLetsIt() {
        assertEquals(Step.NONE, step(9))
        assertEquals(Step.REST, step(10))
        assertEquals(Step.NONE, step(600, rest = null))
    }

    @Test fun openSettingsCloseAndThenItRests() {
        assertEquals(Step.NONE, step(9, covered = true))
        assertEquals(Step.CLOSE_COVERS, step(10, covered = true))
        assertEquals(Step.REST, step(10))
    }

    @Test fun openSettingsCloseEvenWhenItNeverRestsOrMuchLater() {
        assertEquals(Step.CLOSE_COVERS, step(15, rest = null, covered = true))
        assertEquals(Step.CLOSE_COVERS, step(15, rest = 60, covered = true))
    }

    @Test fun aPageLeftOpenCloses() {
        assertEquals(Step.NONE, step(14, rest = 30, page = true))
        assertEquals(Step.CLOSE_PAGE, step(15, rest = 30, page = true))
        assertEquals(Step.REST, step(10, page = true))
    }

    @Test fun aVideoIsNotCutOff() {
        assertEquals(Step.NONE, step(90, page = true, playing = true))
    }

    @Test fun settingsLeftOpenOverAVideoCloseAndTheVideoGoesOn() {
        assertEquals(Step.NONE, step(9, page = true, playing = true, covered = true))
        assertEquals(Step.CLOSE_COVERS, step(10, page = true, playing = true, covered = true))
        assertEquals(Step.CLOSE_COVERS, step(15, rest = null, page = true, playing = true, covered = true))
    }
}
