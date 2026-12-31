package io.github.muserooms.room

import io.github.muserooms.screen.ScreenGeometry
import org.junit.Assert.assertTrue
import org.junit.Test

class SceneBriefTest {
    private val geo = ScreenGeometry(960, 480, ScreenGeometry.ECHO_SHOW_5_DENSITY)

    @Test fun briefAsksBeforeGenerating() {
        val brief = RoomGuide.brief(geo)
        assertTrue(brief.contains("Something like this?"))
        assertTrue(brief.contains("Generate nothing until the owner says yes"))
        assertTrue(brief.contains("must meet all three of these, ahead of anything else"))
    }

    /** Rooms made at half size, which the settings offered up to 0.5.0, still show. */
    @Test fun aRoomMadeAtHalfSizeStillPassesTheShapeCheck() {
        assertTrue(geo.sceneShapeOk(720, 240))
    }
}
