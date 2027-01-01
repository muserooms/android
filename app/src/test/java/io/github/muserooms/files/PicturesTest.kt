package io.github.muserooms.files

import io.github.muserooms.screen.ScreenGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PicturesTest {
    private val budget = Pictures.screenBudget(ScreenGeometry(960, 480))

    @Test fun aSceneOfTheScreensSizeStaysAsItIs() {
        assertEquals(1, Pictures.sample(1440, 480, budget))
        assertEquals(1, Pictures.sample(2880, 960, budget))
    }

    @Test fun aLargerSceneIsMadeSmallerButNotCoarserThanTheScreen() {
        val by = Pictures.sample(9000, 3000, budget)
        assertEquals(4, by)
        assertTrue(9000 / by >= 1440 && 3000 / by >= 480)
    }

    @Test fun aLongStripFitsTheGraphicsChip() {
        assertTrue(60_000 / Pictures.sample(60_000, 300, budget) <= 4096)
    }

    @Test fun whatIsTakenNeverComesNearTheDrawingLimit() {
        for ((w, h) in listOf(10_900 to 3_633, 6_300 to 6_300, 40_000 to 1_000, 1 to 40_000)) {
            assertFalse(Pictures.tooLarge(w, h))
            val by = Pictures.sample(w, h, budget)
            assertTrue("$w x $h", (w / by).toLong() * (h / by) * 4 <= 12_000_000)
        }
    }

    @Test fun tooManyPixelsAreNotTakenEvenWhenTheProductOverflowsAnInt() {
        assertTrue(Pictures.tooLarge(12_000, 4_000))
        assertTrue(Pictures.tooLarge(65_536, 65_536))
    }
}
