package io.github.muserooms.ui.common

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChromeInkTest {
    @Test fun aFreshRoomDecidesFromItsBrightnessAlone() {
        assertTrue(chromeInkDark(0.9f, fresh = true, dark = false))
        assertFalse(chromeInkDark(0.7f, fresh = true, dark = true))
    }

    @Test fun whiteTurnsDeepOnlyOnAReallyBrightWall() {
        assertFalse(chromeInkDark(INK_DARK_AT, fresh = false, dark = false))
        assertTrue(chromeInkDark(INK_DARK_AT + 0.01f, fresh = false, dark = false))
    }

    @Test fun deepStaysDeepInsideTheMargin() {
        assertTrue(chromeInkDark(0.7f, fresh = false, dark = true))
        assertTrue(chromeInkDark(INK_WHITE_AT, fresh = false, dark = true))
        assertFalse(chromeInkDark(INK_WHITE_AT - 0.01f, fresh = false, dark = true))
    }
}
